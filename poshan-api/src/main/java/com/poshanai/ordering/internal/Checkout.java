package com.poshanai.ordering.internal;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.customer.AddressStore;
import com.poshanai.customer.AddressView;
import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import com.poshanai.identity.ConsentService;
import com.poshanai.identity.ConsentType;
import com.poshanai.market.LegalDocument;
import com.poshanai.market.LegalTexts;
import com.poshanai.market.MarketService;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.offering.PlanCell;
import com.poshanai.offering.PlanOfferService;
import com.poshanai.offering.PlanWeek;
import com.poshanai.ordering.AreaCapacity;
import com.poshanai.ordering.CellChoice;
import com.poshanai.ordering.CheckoutCell;
import com.poshanai.ordering.CheckoutPreview;
import com.poshanai.ordering.CheckoutRequest;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.SubscriptionStarted;
import com.poshanai.ordering.SubscriptionStatus;
import com.poshanai.payment.ChargeOrder;
import com.poshanai.payment.ChargeService;
import com.poshanai.payment.MoneyLine;
import com.poshanai.payment.TaxPart;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Works out what a new subscription contains and costs, and stores it. Preview and order are the same calculation. */
@Service
@RequiredArgsConstructor
public class Checkout {

    private static final Duration TIME_TO_PAY = Duration.ofMinutes(30);
    /** Without letters and digits that look alike. */
    private static final String CONTRACT_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final CellPlanner cellPlanner;
    private final WeekPlanner weekPlanner;
    private final PlanOfferService planOfferService;
    private final MealOfferService mealOfferService;
    private final DietaryProfileService dietaryProfileService;
    private final AddressStore addressStore;
    private final CoverageService coverageService;
    private final WeekClock weekClock;
    private final SettingsService settingsService;
    private final ChargeService chargeService;
    private final MarketService marketService;
    private final LegalTexts legalTexts;
    private final ConsentService consentService;
    private final ObjectProvider<AreaCapacity> areaCapacity;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CheckoutPreview preview(UUID userId, CheckoutRequest request) {
        List<String> blockers = new ArrayList<>();
        DietaryProfile wishes = dietaryProfileService.of(userId);
        if (!wishes.noAllergyConfirmed()) {
            blockers.add("At the moment we cannot cook safely for anyone with a food allergy or coeliac disease."
                    + " Please confirm that nobody who will eat these meals has one.");
        }
        if (!wishes.saved()) {
            blockers.add("Please save your dietary profile first.");
        }
        if (subscriptionRepository.existsByUserIdAndStatusNot(userId, SubscriptionStatus.ENDED)) {
            blockers.add("You already have a subscription.");
        }
        Optional<PlanWeek> plan = planOfferService.weekOf(request.planId(), request.startWeek());
        if (plan.isEmpty()) {
            blockers.add("This plan is not available in that week.");
        }
        Optional<UUID> area = addressStore
                .forWeek(userId, request.startWeek())
                .filter(address -> address.verified() && address.covered())
                .flatMap(address -> coverageService.areaOf(address.market(), address.postcode()));
        if (area.isEmpty()) {
            blockers.add("Please enter a delivery address in an area where we deliver.");
        }
        boolean abroad = area.isPresent()
                && plan.isPresent()
                && !coverageService.marketOf(area.get()).equals(plan.get().market());
        if (abroad) {
            blockers.add("This plan is sold in another country.");
        }
        if (area.isEmpty() || plan.isEmpty() || abroad) {
            return new CheckoutPreview(
                    plan.map(PlanWeek::planName).orElse(""),
                    request.startWeek(),
                    List.of(),
                    0,
                    0,
                    0,
                    0,
                    List.of(),
                    true,
                    clock.instant(),
                    blockers,
                    null,
                    false);
        }
        UUID areaId = area.get();
        requireOpenWeek(areaId, request.startWeek());
        List<CheckoutCell> cells = cells(request, plan.get(), areaId, wishes);
        boolean unsolved = cells.stream().anyMatch(cell -> cell.problem() != null);
        List<CheckoutCell> ordered = cells.stream()
                .filter(cell -> cell.problem() == null && !cell.leftOut())
                .toList();
        if (ordered.isEmpty()) {
            blockers.add("Choose at least one meal.");
        }
        areaCapacity.ifAvailable(capacity -> {
            if (!hasRoom(capacity, areaId, ordered, request.portions())) {
                blockers.add("The kitchens in your area are full in that week. Please choose a later week.");
            }
        });
        int mealsCents = request.portions()
                * ordered.stream().mapToInt(cell -> cell.meal().priceCents()).sum();
        int deliveries = (int) ordered.stream()
                .map(cell -> cell.date() + "/" + cell.window())
                .distinct()
                .count();
        int feeCents = deliveries * weekPlanner.deliveryFee(areaId, request.startWeek());
        return new CheckoutPreview(
                plan.get().planName(),
                request.startWeek(),
                cells,
                mealsCents,
                deliveries,
                feeCents,
                mealsCents + feeCents,
                taxes(
                        ordered,
                        request.portions(),
                        feeCents,
                        marketService
                                .require(plan.get().market())
                                .taxShares(invoiceAddress(userId, request.startWeek())
                                        .region())),
                true,
                weekClock.lockOf(areaId, request.startWeek().plusWeeks(1)),
                blockers,
                termsToAccept(userId, plan.get().market()),
                blockers.isEmpty() && !unsolved);
    }

    private String termsToAccept(UUID userId, String market) {
        String version =
                legalTexts.current(market, LegalDocument.CUSTOMER_TERMS).version();
        return consentService.has(userId, ConsentType.CUSTOMER_TERMS, version) ? null : version;
    }

    /** @return the id of the subscription, which now waits for its first payment */
    @Transactional
    public UUID create(
            UUID userId, CheckoutRequest request, int shownTotalCents, String paymentMethod, String acceptedTerms) {
        CheckoutPreview preview = preview(userId, request);
        if (!preview.payable()) {
            throw new BusinessRuleViolationException(
                    preview.blockers().isEmpty()
                            ? "Some meals do not fit. Swap them, leave them out or add a delivery window."
                            : String.join(" ", preview.blockers()));
        }
        if (preview.totalCents() != shownTotalCents) {
            throw new BusinessRuleViolationException("The price has changed. Please check your order again.");
        }
        if (preview.termsToAccept() != null) {
            if (!preview.termsToAccept().equals(acceptedTerms)) {
                throw new BusinessRuleViolationException("Please read and accept our terms for this country first.");
            }
            consentService.grant(userId, ConsentType.CUSTOMER_TERMS, acceptedTerms);
        }
        UUID areaId = addressStore
                .forWeek(userId, request.startWeek())
                .flatMap(address -> coverageService.areaOf(address.market(), address.postcode()))
                .orElseThrow();
        Subscription subscription = subscriptionRepository.save(new Subscription(
                userId,
                newContractNo(),
                preview.planName(),
                areaId,
                request,
                paymentMethod,
                clock.instant(),
                clock.instant().plus(TIME_TO_PAY)));
        ServiceWeek week = serviceWeekRepository.save(new ServiceWeek(
                subscription, request.startWeek(), weekPlanner.deliveryFee(areaId, request.startWeek())));
        List<CustomerMeal> meals = new ArrayList<>();
        for (CheckoutCell cell : preview.cells()) {
            for (int portion = 1; portion <= request.portions(); portion++) {
                CustomerMeal meal = new CustomerMeal(week, cell.date(), cell.category(), portion);
                if (cell.meal() != null) {
                    meal.plan(cell.meal(), cell.window());
                }
                if (cell.leftOut()) {
                    meal.leaveOut(MealReason.CUSTOMER);
                }
                meal.markChosen(request.choiceFor(cell.date().getDayOfWeek(), cell.category())
                        .isPresent());
                meals.add(customerMealRepository.save(meal));
            }
        }
        InvoiceAddress invoiceAddress = invoiceAddress(userId, request.startWeek());
        week.owes(chargeService.open(new ChargeOrder(
                week.getId(),
                userId,
                coverageService.marketOf(week.getAreaId()),
                paymentMethod,
                invoiceAddress.text(),
                invoiceAddress.region(),
                WeekPlanner.bill(meals, week.getDeliveryFeeCents()))));
        return subscription.getId();
    }

    /** The first week has been paid. */
    @Transactional
    public void activate(UUID subscriptionId) {
        Subscription subscription =
                subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow();
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            return;
        }
        subscription.activate();
        ServiceWeek first = firstWeek(subscription);
        first.paidInAdvance();
        auditService.record(
                AuditAction.SUBSCRIPTION_STARTED,
                subscription.getUserId(),
                null,
                "subscription",
                subscriptionId,
                Map.of("startWeek", subscription.getStartWeek().toString()));
        applicationEventPublisher.publishEvent(new SubscriptionStarted(
                Ids.newId(),
                subscription.getUserId(),
                coverageService.marketOf(subscription.getAreaId()),
                subscription.getContractNo(),
                subscription.getPlanName(),
                subscription.getStartWeek(),
                chargeService.view(first.getChargeId()).amountCents()));
    }

    /** Nobody paid in time. Nothing was ordered, so the meals go. */
    @Transactional
    public void expire(UUID subscriptionId) {
        Subscription subscription =
                subscriptionRepository.findByIdForUpdate(subscriptionId).orElseThrow();
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            return;
        }
        subscription.end(clock.instant());
        ServiceWeek first = firstWeek(subscription);
        first.unpaid();
        customerMealRepository.deleteByServiceWeekId(first.getId());
    }

    @Transactional(readOnly = true)
    public UUID firstCharge(UUID subscriptionId) {
        return firstWeek(subscriptionRepository.findById(subscriptionId).orElseThrow())
                .getChargeId();
    }

    /** Who the invoice is for. */
    InvoiceAddress invoiceAddress(UUID userId, LocalDate week) {
        return addressStore
                .forWeek(userId, week)
                .map(address -> new InvoiceAddress(
                        address.recipientName() + ", " + String.join(", ", address.lines()), address.region()))
                .orElse(new InvoiceAddress("", null));
    }

    private ServiceWeek firstWeek(Subscription subscription) {
        return serviceWeekRepository
                .findBySubscriptionIdAndWeek(subscription.getId(), subscription.getStartWeek())
                .orElseThrow();
    }

    /** The weeks a first order can start in, or none while nobody knows where to deliver. */
    @Transactional(readOnly = true)
    public List<LocalDate> startWeeks(UUID userId) {
        List<AddressView> addresses = addressStore.of(userId);
        return addresses.isEmpty()
                ? List.of()
                : coverageService
                        .areaOf(
                                addresses.getLast().market(),
                                addresses.getLast().postcode())
                        .map(this::openWeeks)
                        .orElse(List.of());
    }

    private List<LocalDate> openWeeks(UUID areaId) {
        LocalDate first = weekClock.firstOpenWeek(areaId);
        int ahead = settingsService.number(BusinessParameter.SCHEDULE_AHEAD_WEEKS, areaId, weekClock.today(areaId));
        return first.datesUntil(first.plusWeeks(ahead + 1L), Period.ofWeeks(1)).toList();
    }

    private void requireOpenWeek(UUID areaId, LocalDate week) {
        if (week.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new InvalidInputException("A week starts on a Monday.");
        }
        List<LocalDate> open = openWeeks(areaId);
        if (!open.contains(week)) {
            throw new BusinessRuleViolationException(
                    "The first week can be from " + open.getFirst() + " to " + open.getLast() + ".");
        }
    }

    private List<CheckoutCell> cells(CheckoutRequest request, PlanWeek plan, UUID areaId, DietaryProfile wishes) {
        List<CheckoutCell> cells = new ArrayList<>();
        for (PlanCell planCell : plan.cells()) {
            if (!request.days().contains(planCell.weekday())
                    || !request.categories().contains(planCell.category())) {
                continue;
            }
            LocalDate date = request.startWeek().with(TemporalAdjusters.nextOrSame(planCell.weekday()));
            CellPlanner.Cell cell = cellPlanner.plan(planCell, date, areaId, request.windows(), wishes);
            Optional<CellChoice> choice = request.choiceFor(planCell.weekday(), planCell.category());
            boolean leftOut = choice.isPresent() && choice.get().mealId() == null;
            UUID wanted =
                    choice.map(CellChoice::mealId).orElse(planCell.mealIds().getFirst());
            MealOffer meal = cell.options().stream()
                    .filter(option -> option.mealId().equals(wanted))
                    .findFirst()
                    .orElse(null);
            MealReason problem = null;
            if (!leftOut && cell.window() == null) {
                problem = MealReason.NO_WINDOW;
            } else if (!leftOut && meal == null) {
                problem = cell.problem() == null ? MealReason.NOT_AVAILABLE : cell.problem();
            }
            // Shown with its name even if it cannot be ordered, so that the customer knows what the problem is about.
            MealOffer shown = meal != null || leftOut
                    ? meal
                    : mealOfferService.find(wanted, date).orElse(null);
            cells.add(new CheckoutCell(
                    date,
                    planCell.category(),
                    cell.window(),
                    shown,
                    leftOut,
                    problem,
                    cell.options().stream()
                            .filter(option -> !option.mealId().equals(wanted))
                            .toList()));
        }
        return cells;
    }

    private boolean hasRoom(AreaCapacity capacity, UUID areaId, List<CheckoutCell> ordered, int portions) {
        return ordered.stream()
                .collect(Collectors.groupingBy(CheckoutCell::date, Collectors.counting()))
                .entrySet()
                .stream()
                .allMatch(day -> capacity.hasRoom(
                        areaId,
                        day.getKey(),
                        day.getValue() * portions
                                + customerMealRepository.countOrdered(
                                        areaId,
                                        day.getKey(),
                                        List.of(MealStatus.SKIPPED, MealStatus.CANCELLED, MealStatus.FAILED))));
    }

    private static List<TaxPart> taxes(List<CheckoutCell> ordered, int portions, int feeCents, List<String> shares) {
        List<MoneyLine> lines = new ArrayList<>();
        ordered.forEach(cell -> lines.add(new MoneyLine(
                "", cell.meal().priceCents() * portions, cell.meal().taxPercent())));
        if (feeCents > 0) {
            BigDecimal rate = ordered.stream()
                    .map(cell -> cell.meal().taxPercent())
                    .max(Comparator.naturalOrder())
                    .orElse(BigDecimal.ZERO);
            lines.add(new MoneyLine("", feeCents, rate));
        }
        return TaxPart.of(lines, shares);
    }

    private static String newContractNo() {
        StringBuilder number = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            number.append(i > 0 && i % 4 == 0 ? "-" : "")
                    .append(CONTRACT_ALPHABET.charAt(RANDOM.nextInt(CONTRACT_ALPHABET.length())));
        }
        return number.toString();
    }
}
