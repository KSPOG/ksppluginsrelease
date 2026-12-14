# M00 baseline audit

Verified baseline: v4.7.14, PR #599, merge 84961c070b6fac09296bc2a2d91315faee2af832. Development HEAD bf20604f9ffbb01ced9a2906325bcc93251695c3. Historical baseline v4.7.0: 33aa49e44ce2739b43744ec3cbd95fcc42a331df.

## Historical changes

PRs #587-#593 addressed liquidity diagnostics, validation isolation, startup risk, funding evidence, sidebar client data, account isolation and dashboard lifecycle respectively. #594 introduced client session identity and presentation invalidation; #595 improved statistical classification; #596-#599 unified presentation state, dashboard metrics, navigation and settlement counts. Cumulative diff: 33 files, 1640 insertions, 269 deletions. Open PRs #410 and #372 inspected; neither modifies Flipper files.

## Compatibility inventory

Configuration group kspstandaloneflipper retains all 37 original keys, types and defaults. Historical 133 regression suites retained; ClientSessionTest, PresentationSnapshotTest and SidebarLifecycleTest added, giving 136 suites. ValidationIsolationProbe and DebugProbe also passed. No regression suite removed.

## Architecture audit

- Accounting: SlotBook, Trade, CapitalRisk and ExecutionModel provide reservation, exposure and settlement infrastructure. Recovery-specific valuation and live reconciliation remain outstanding.
- Persistence: StandaloneFlipperJournal provides integrity checks, startup recovery and checkpoints; HoldRecovery and OfferRecovery handle position recovery. Fault-injection and live recovery qualification remain outstanding.
- Statistics: History.Stats and ClientSession provide historical aggregation and process-session identity. Live restart and historical discrepancy verification remain outstanding.
- Research: AutoResearch, ResearchStore, PaperPortfolio and StandaloneFlipperMarket provide research and simulated accounting foundations. Data quality, paper realism and resource qualification remain outstanding.
- Workers: StandaloneFlipperMarket owns scheduled execution and shutdown; StandaloneFlipperPlugin manages lifecycle and hot unload. Extended lifecycle and performance qualification remain outstanding.
- Presentation: StandaloneFlipperScript publishes synchronized PresentationSnapshot instances consumed by sidebar, overlay and History dashboard. Additional dashboard views, recovery metrics and visual qualification remain outstanding.

## Reproducible validation

Use tools/validate.py with actual Microbot 2.6.74 and Source Loader 2.3.3 JARs, Java 11 target. v4.7.14 passed 136 regression suites and both probes, exit code 0. Published tree 3184cd3e68eba1768174f727391e64fa3de32794 matches the locally validated tree. GitHub workflow 49408700740 was skipped. Automated qualification is not equivalent to live qualification.
