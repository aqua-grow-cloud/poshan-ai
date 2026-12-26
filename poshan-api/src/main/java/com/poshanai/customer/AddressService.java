package com.poshanai.customer;

import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.market.MarketService;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.CoverageView;
import java.util.List;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** The customer's own delivery address. The map is asked before the transaction that saves the answer. */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AddressService {

    private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 /()-]{5,24}");

    private final AddressLookup addressLookup;
    private final AddressStore addressStore;
    private final CoverageService coverageService;
    private final MarketService marketService;
    private final UserAccountService userAccountService;

    /** The addresses in use now and from a later week on, earliest first. */
    public List<AddressView> mine(AccountView caller) {
        return addressStore.of(caller.id());
    }

    public AddressView save(AccountView caller, AddressInput input) {
        userAccountService.requireVerifiedEmail(caller.id());
        if (!PHONE.matcher(input.phone().strip()).matches()) {
            throw new InvalidInputException("This is not a phone number.");
        }
        AddressInput checked = new AddressInput(
                input.market(),
                input.recipientName(),
                marketService.require(input.market()).check(input.place()),
                input.phone(),
                input.instructions(),
                input.unattendedAllowed());
        CoverageView coverage =
                coverageService.check(checked.market(), checked.place().postcode());
        return addressStore.save(caller.id(), checked, coverage, locate(checked));
    }

    /** Null when nobody could say: the address is kept but cannot be ordered to until it is confirmed. */
    private Coordinates locate(AddressInput input) {
        try {
            return addressLookup
                    .locate(input.market(), input.place())
                    .orElseThrow(() ->
                            new InvalidInputException("We cannot find this address. Check it for typing errors."));
        } catch (ExternalServiceException unavailable) {
            log.warn("An address was saved without being checked: the lookup is not available");
            return null;
        }
    }
}
