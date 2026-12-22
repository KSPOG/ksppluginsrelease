# Shared GE prices

New production consumers use `KspGePrices`: a lazy, credential-free public Flipping Copilot protobuf market stream, with fresh OSRS Wiki prices as fallback. It does not consume Copilot's private recommendation model. The HAR provided for this change contained only images and is not included in the repository.

- `copilotQuote(id, maxAgeSeconds)`: preferred pair for plugins retaining their own existing Wiki cache.
- `marketQuote(id)`: public Copilot first, then cached Wiki latest. Both sides come from the same observation; no synthetic/mixed spread.
- `realTimePrices(id)`: adapter for legacy Microbot WikiPrice callers; falls back to their pre-existing Microbot lookup if no shared quote is available.
- `wikiQuote(id, age)`: async fallback for plugins with existing dedicated public streams, without starting an additional Copilot connection.

Both sides must be positive, within the OSRS integer price range, ordered, timestamped and within the age bound. Stream snapshots and heartbeats must be current. The transport honors Retry-After, stops on 401/403, and retires when not requested. No new network operation runs on RuneLite's client thread. Existing consumer budget, GE limit, profitability, membership and other safeguards remain in place. The standalone flipper uses a coherent whole-provider snapshot (Wiki metadata/volumes are still required); its default is Copilot, with Wiki fallback when the stream is unavailable. An explicit saved Wiki selection still wins.

GE Flipper's Copilot recommendation overlay remains unchanged: it executes the selected recommendation, not an independent market-price calculation.

Run `kspsupport/tests/KspGePricesRegression.java` with assertions enabled; the loopback tests cover the existing public protocol, credential-free POST, split frames, sparse updates, invalid/stale data, rate limit/denial, Wiki parsing and integer bounds. Live endpoint access and in-game operation require a client smoke test.
