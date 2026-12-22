# Shared GE prices

New production consumers use `KspGePrices`: a lazy, credential-free public Flipping Copilot protobuf market stream, with fresh OSRS Wiki prices as fallback. It does not consume Copilot's private recommendation model. The HAR provided for this change contained only images and is not included in the repository.

- `copilotQuote(id, maxAgeSeconds)`: preferred pair for plugins retaining their own existing Wiki cache.
- `marketQuote(id)`: public Copilot first, then cached Wiki latest. Both sides come from the same observation; no synthetic/mixed spread.
- `realTimePrices(id)`: adapter for legacy Microbot WikiPrice callers; falls back to their pre-existing Microbot lookup if no shared quote is available.
- `wikiQuote(id, age)`: async fallback for plugins with existing dedicated public streams, without starting an additional Copilot connection.

Both sides must be positive, within the OSRS integer price range, ordered, timestamped and within the age bound. Stream snapshots and heartbeats must be current. The transport honors Retry-After, stops on 401/403, and retires when not requested. No new network operation runs on RuneLite's client thread. Existing consumer budget, GE limit, profitability, membership and other safeguards remain in place. The standalone flipper uses a coherent whole-provider snapshot (Wiki metadata/volumes are still required); its default is Copilot, with Wiki fallback when the stream is unavailable. An explicit saved Wiki selection still wins.

GE Flipper's Copilot recommendation overlay remains unchanged: it executes the selected recommendation, not an independent market-price calculation.

Run `kspsupport/tests/KspGePricesRegression.java` with assertions enabled; the loopback tests cover the existing public protocol, credential-free POST, split frames, sparse updates, invalid/stale data, rate limit/denial, Wiki parsing and integer bounds. Live endpoint access and in-game operation require a client smoke test.

## Passive offer targets

The raw market quote remains unchanged: `buy` is the recent high (instant-buy side),
and `sell` is the recent low (instant-sell side). Do not globally swap the wire
fields: risk calculations, market analysis and liquidation/wealth valuation need
the original sides. Passive execution instead uses explicit `passiveBuy`,
`passiveSell`, and `passiveRealTimePrices` helpers.

Production selection and purchase/sale offers use low-side input and high-side
output prices. Configured markup/discount is measured from the passive side and
the offer cannot cross beyond the other observed side. New/reset processing
profiles use zero initial markup/discount. Existing saved settings are respected.
Retry prices are monotonic within a fixed spread, rounded to integer GP and
blocked at the crossing price; the supported processing buy-reprice paths check
the retry-adjusted complete recipe against their existing profit gates and
retain cash/ownership checks. Smart Enchant retains its own planned-cost and
budget reconciliation. F2P Gathering Profit retains its funded-order cost cap
and bounds adaptive prices to a valid live spread. Previously acquired output
liquidation still follows each plugin's sale policy: a later price change can
result in a loss, so a projected margin is not a guarantee of realised profit.

Updated: Smart Enchant, Smart Superheat, Smart Smelter, Jewelry Crafter, AIO
Factory, Bones to Bananas, F2P Gathering Profit, F2P High Alch Trader, Account
Builder, F2P Clue Solver and Bank Seller (passive sale default). Standalone GE
Flipper and Price Suggestor already default to passive pricing; their risk
models and manual quick-trade mode are unchanged. Bond Goal and GE Looter
estimate costs/values rather than place market offers and retain their conservative
valuation. The recommendation-based GE Flipper uses Copilot's own suggestions
and is unchanged.

These calculations use observed low/high trades, not Copilot's personalised
per-item price API. Passive orders may fill slowly or not at all. Existing
saved quick-trade settings and configured initial offsets remain intact.


## Per-plugin Price Source

Every GE-price consumer now exposes its own `Price Source` dropdown:

- **CoPilot + Wiki fallback** (recommended/default): validated public CoPilot prices first, fresh Wiki prices otherwise.
- **CoPilot only**: no Wiki live-price fallback; unpriced items cannot be traded.
- **OSRS Wiki only**: no CoPilot price lookup for that consumer; waits if Wiki cannot supply a valid quote.

Existing Standalone Flipper values `FLIPPING_COPILOT` and `OSRS_WIKI` retain their meaning.
Standalone uses one coherent provider snapshot at a time; the other processing
plugins may use a complete CoPilot or Wiki pair per item. Wiki item mappings,
trade limits and historical volumes are metadata and may remain necessary
even in CoPilot-only mode. Price Suggestor and Bank Seller keep their existing
CoPilot public-data permission switch; Wiki-only does not need that permission.
Automatic selling still requires separate explicit opt-in.

The original GE Flipper (recommendation follower) additionally retains **CoPilot
recommendation** as its default. Selecting an alternative price source changes
only a verified numeric price prompt; it never changes the suggested item or
quantity, and refuses a price that worsens the recommended buy/sell price.
It still requires the installed Copilot recommendation plugin.

Switch source between cycles with the plugin stopped/restarted to rebuild
any uncommitted recipe/order plan. Existing live GE orders and collection
journals are preserved; changing a source is not an instruction to cancel
them. Strict modes refuse missing quotes rather than substitute RuneLite
guide prices. Existing valuation-only Kebab Buyer, Mug Filler, Wine Grabber,
GE Looter and Bond Goal use the selected market for their GP estimates;
their actual collection/shop behavior is unchanged. For conservative estimates,
inputs use recent high and outputs recent low, rather than projected passive
offer prices.

Included: Smart Enchant, Smart Superheat, Smart Smelter, Jewelry Crafter,
AIO Factory, Bones to Bananas, F2P Gathering Profit, F2P High Alch Trader,
Account Builder, F2P Clue Solver, Bank Seller, Price Suggestor, Standalone
GE Flipper, the original GE Flipper, Bond Goal, GE Looter, Kebab Buyer,
Mug Filler and Wine Grabber. Movement/banking-only users of the GE area
(Autorun, Verified Bank and Local Mule) do not consume market prices.

## Reference price selections

- **GE Guide Prices:** the Jagex GE guide value (`ItemPrice.getPrice()`) from RuneLite's already-loaded item-price cache.
- **RuneLite Prices:** RuneLite's separate cached normal-world Wiki valuation (`ItemPrice.getWikiPrice()`), independent of the global RuneLite `useWikiItemPrices` preference.

Each reference source supplies one estimate per exact tradeable item ID; buy and sell share that anchor before offsets. Neither is a high/low trade spread or a guarantee of liquidity. Missing/non-positive/overflow values are unavailable; the selected reference never falls back to another source. The local cache is reread every 30 seconds; local read age does not represent the age of an executed trade. No new HTTP calls are issued by either reference mode. Live source defaults and their timestamped spread handling remain unchanged. Markups, discounts and bounded 2% retry increments apply to the reference anchor in the processing price services that accept them; existing profitability, tax, inventory, and budget checks remain in force.

The shared source dropdown exposes both reference modes for conversion, purchasing and valuation plugins, Bank Seller and Price Suggestor; the recommendation GE Flipper can use them only when its existing recommendation price guard permits. Standalone GE Flipper deliberately retains its three observed-spread modes: a single reference price cannot supply an independently verified flipping margin, price-side age, or liquidity. The standalone risk model is unchanged.

Smart Enchant now displays the selected source, priced staff/recipe combinations, best evaluated recipe even when blocked, tax, spendable cash and more specific wait reasons. Smart Superheat labels reference estimates instead of calling them Wiki or CoPilot. Guide-price projections may differ from actual fills; neither reference mode is automatically enabled.
