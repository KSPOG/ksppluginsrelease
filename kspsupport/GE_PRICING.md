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
