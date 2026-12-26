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

## Alternatives considered

- **One installation per country:** simpler and keeps the data apart, but the owner wants one website.
- **A price, tax rate and kitchens per market on each meal:** one meal for all countries, but every reader of a meal
  would have to know the market first.

## Consequences

- Still German everywhere, and to be done in later steps: the address form and the visitor's choice of country, notice
  before automatic payments, bank details, food law, tax and invoices, legal texts. **India must not be opened before
  these are done.**
- A postcode still belongs to one area across all markets. German and Indian ones differ in length; a second country
  with five digits needs the market in that key first.
- Data of people in the EU and in India share a database. Whether that is allowed, and where the servers may stand, has
  to be checked before the EU opens.
- The configured limits for India (refunds above ₹1,000 need a second person, at most ₹10,000 for a meal) are a first
  proposal, not a decision of the business.
- A new country with known rules is configuration; one with new rules is code.
