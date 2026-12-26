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

## Alternatives considered

- **One installation per country:** simpler and keeps the data apart, but the owner wants one website.
- **A price, tax rate and kitchens per market on each meal:** one meal for all countries, but every reader of a meal
  would have to know the market first.

## Consequences

- Still German everywhere, and to be done in later steps: money and times on most screens and in mails, the address
  form and the visitor's choice of country, notice before automatic payments, bank details, food law, tax and invoices,
  legal texts. **India must not be opened before these are done.**
- A postcode still belongs to one area across all markets. German and Indian ones differ in length; a second country
  with five digits needs the market in that key first.
- Data of people in the EU and in India share a database. Whether that is allowed, and where the servers may stand, has
  to be checked before the EU opens.
- A new country with known rules is configuration; one with new rules is code.
