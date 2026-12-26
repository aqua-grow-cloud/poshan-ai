# ADR 0015: One website sells in several countries

Status: accepted (2026-12-26)

## Context

The commercial service (ADR 0014) was built for Germany: euros, five-digit postcodes, Berlin time, VAT. The owner wants
to sell in India first and keep the EU possible, on the same website.

## Decision

Decided by the owner:

- **India and the EU, by configuration.** German rules are not replaced; what differs is configured per country.
- **One website and one installation** for all countries.

Decided for the implementation:

- **A market is a country**, named by its two-letter code, not "the EU": postcodes, tax rates and sometimes the
  currency differ within the EU. Germany (`DE`) and India (`IN`) are configured under `poshan.commercial.markets`.
- **An area, a partner organisation and a meal belong to one market for good.** A plan has the market of its
  nutritionist. Customers, kitchens, orders and money follow from these. A recipe has no market: sold in two countries
  it becomes two meals, each with its own price, tax rate and kitchens.
- **Nothing crosses a market.** The server refuses a kitchen or courier outside the partner's market, a meal with
  kitchens of another market, a plan with meals of another market, and an order of a plan from another market.
- **Nobody gets a market by default.** Whoever creates an area, partner or meal names the country. The database default
  `DE` exists only for the previous release.
- **Open and closed.** A closed market can be prepared, but its areas cannot open and count as not served. India stays
  closed until `POSHAN_MARKET_IN_OPEN` is set.

- **Money and time follow the market.** An amount is stored in hundredths, always with the market it belongs to, and is
  charged and shown in that market's currency. Only currencies with two decimals can be configured. Weeks lock, months
  close and days begin by the market's own time. What belongs to no market, such as the audit log, is shown in the time
  of the person who reads it, with the name of the time zone.
- **The currency of a market never changes in the configuration**: old amounts would change with it.
- **Business parameters per market.** The value for an area counts first, then the market's, then the one for everywhere,
  then the market's configured default, then the general default. An amount cannot be set for everywhere. Each market
  can have its own defaults and highest values, and has a highest price for meals and partner rates.
- **The list of markets is public**, because a visitor needs the currency to read a price.
- **Addresses follow the market.** Its configuration says what a postcode looks like and is called, which states there
  are, and which of the known forms an address has: street and number, or building and street with a state. The server
  checks an address and writes its lines, in one place; everybody else shows those lines.
- **A postcode counts together with its market**, so two countries can both have a 70173. Whoever asks about a postcode,
  plans or meals names the country.
- **Visitors choose their country** on the pages that show plans, once more than one is open. Until they do, it is the
  one their device's clock belongs to, else the first. The choice stays in the browser; saving an address sets it.
- **A subscription stays in its country.** After a move abroad its weeks are left out, as for any address without
  service, and the customer starts a new one there.
- **Bank accounts follow the market:** an IBAN, or an account number with the IFSC of the branch. An Indian account
  number has no check digits, so the web app asks for it twice.
- **Notice before an automatic payment, where the market asks for it** (`payment-notice`; India: 24 hours, from the
  Reserve Bank's [e-mandate framework of 2026](https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=13374)). Once a
  week is fixed we mail the amount, the time, the reason and the contract number. The time counts from when that mail has
  left, and no charge of a running subscription can pass before it, not even with another card. A notice that cannot be
  sent in time means no charge: the week is given up and the subscription goes on. The first payment needs no notice,
  because the customer makes it. India fixes its weeks on Wednesday instead of Thursday, so kitchens keep their time; the
  settings refuse a last payment try less than 25 hours after that.
- **Food rules are part of a market** (`food-licence`, `vegetarian-mark`, `eggs-vegetarian`, `allergens`). India's come
  from the Food Safety and Standards (Labelling and Display) Regulations, 2020, in the
  [edition of 4 December 2026](https://www.fssai.gov.in/docs/food-law/regulations/Comp_Labelling_Display_Version_IX_04_12_2026.pdf):
  - A kitchen states its FSSAI licence number of 14 digits before it can be approved. It stands on every label, with our
    own number (`POSHAN_MARKET_IN_FOOD_LICENCE`), which is also shown with each meal before the order.
  - Each meal carries the green dot or the brown triangle, on the screens and on the labels.
  - **Food with egg is not vegetarian in India**, but is in Germany. `offering.DietRules` alone decides this, so menus,
    wishes, plans, orders and replaced ingredients all follow it.
  - Allergens carry the names the market prescribes, and the prescribed ones come first. Others that we know, such as
    sesame and mustard in India, are shown all the same: leaving one out could harm somebody.
- **Tax and invoices are part of a market** (`tax`, `seller`, `partner-tax-number`, `partner-sales-tax-number`). India's
  come from the [CGST Rules, 2017](https://cbic-gst.gov.in/pdf/01012020-CGST-Rules-2017-Part-A-Rules.pdf), rule 46 for
  invoices and rule 53 (1A) for credit notes:
  - A meal can only have a tax rate of its market, and invoices call the tax by its name there.
  - In India half of the tax goes to the country (CGST) and half to the state (SGST, or UTGST in five union
    territories). A delivery to another state than the seller's carries IGST instead. Our own state is the one our GSTIN
    begins with. Both halves are rounded alike, so the tax is always their sum.
  - **Invoice numbers count per market and tax year**, without gaps: `DE-2027-0000001`, and `IN-26-27-0000001` because
    India's tax year starts in April. India allows at most 16 characters and wants a number to be unique within the tax
    year. Invoices from before keep their eight digits.
  - An invoice keeps the seller, the names of the taxes, the state and the notes as they were on the day of issue. A
    credit note names the invoice it corrects.
  - Partners in India state their PAN, and their GSTIN if they are registered. The GSTIN has to contain the PAN.

- **Each market has its own legal texts** (`legal`): terms for customers, terms for partners and a privacy notice, each a
  plain text file in `resources/legal/<country>`, named with its version. The company details, customer care and the
  contact for complaints are settings, shown at `/company` and linked below every page.
  - **The server keeps the texts, not the web app**, so that the mail that confirms an order can carry the full terms. The
    law wants that mail in Germany ([section 312f BGB](https://www.gesetze-im-internet.de/bgb/__312f.html)), and a mail
    stays the same when the website changes.
  - What somebody accepted is stored with country and version, for example `IN-2026-12-draft2`. A file never changes once
    people could agree to it; new words are a new file and a new version in the settings.
  - Customers accept the terms of the country they sign up in. **An order in another country, or after the terms changed,
    asks for them once more.** Running subscriptions go on under the terms they began with.
  - A version with "draft" in its name is shown and mailed as a draft. All texts are drafts today: they describe what the
    service does, and what a lawyer or the business has to decide stands in square brackets.
  - The mail before an automatic payment names the contact for complaints. India's
    [E-Commerce Rules, 2020](https://taxguru.in/wp-content/uploads/2020/07/Consumer-Protection-E-Commerce-Rules-2020.pdf)
    want a grievance officer with name, designation and contact (rule 4 (4)), who confirms a complaint within 48 hours and
    settles it within a month (rule 4 (5)).

## Alternatives considered

- **One installation per country:** simpler and keeps the data apart, but the owner wants one website.
- **A price, tax rate and kitchens per market on each meal:** one meal for all countries, but every reader of a meal
  would have to know the market first.

## Consequences

- **No country may take real money, and India must not be opened, before a lawyer has replaced the drafts** and the company
  details are set. The change that adds a real payment provider has to refuse to start with drafts.
- For the lawyer in India: rule 4 (1) of the E-Commerce Rules asks for a company and a contact person who lives in India;
  rule 7 (1) asks for a ticket number for every complaint, which customers do not see yet. The parts of the Digital
  Personal Data Protection Act, 2023 about notice, consent and rights are expected to apply from
  [13 May 2027](https://www.azbpartners.com/?p=87811).
- Subscribers are not told about new terms yet, and nobody can delete their account by themselves.
- A tax adviser has to confirm the rates (Germany 7 and 19 %, India 5 and 18 %), the service code 996331 and the rate of
  the delivery fee, which is the highest of the meals. There is one GSTIN for all of India; with kitchens in a second
  state we need one there as well, and the settings then have to hold several.
- What we owe partners is not yet a tax document: nothing is withheld (TDS), and partners send no tax invoices.
- In India the framework gives the duty to notify, and to let the customer refuse a payment, to the customer's bank. Our
  mail does not replace that. The payment provider for India has to pass the announcement on to the bank; a refusal there
  reaches us as a refused payment. The framework also wants a contact for complaints, which that mail names.
- Labels do not carry everything yet. Both markets want the cereal itself to be named (wheat, not "cereals with
  gluten"), which the catalogue does not know. India also wants the FSSAI logo, for which we need the official file, and
  the kitchen's own number before the order, when we do not know the kitchen yet. An expert has to check a label before
  real sales.
- Data of people in the EU and in India share a database. Whether that is allowed, and where the servers may stand, has
  to be checked before the EU opens.
- The configured limits for India (refunds above ₹1,000 need a second person, at most ₹10,000 for a meal) are a first
  proposal, not a decision of the business.
- A new country with known rules is configuration and three legal texts; one with new rules is code.
