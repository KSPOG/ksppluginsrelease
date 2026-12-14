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

## Exact configuration inventory

Compared v4.7.0 and merged v4.7.15: identical key, return type and default for every entry.

| Key | Type | Default |
|---|---|---|
| `abortStale` | `boolean` | `false` |
| `adaptiveMarketRisk` | `boolean` | `false` |
| `adaptiveOfferTiming` | `boolean` | `false` |
| `adaptivePricing` | `boolean` | `false` |
| `allowMembers` | `boolean` | `false` |
| `automatic` | `boolean` | `true` |
| `automaticPaperTrading` | `boolean` | `true` |
| `budget` | `int` | `1000000` |
| `crashPercent` | `int` | `10` |
| `excludedIds` | `String` | `""` |
| `execute` | `boolean` | `false` |
| `fundFromBank` | `boolean` | `false` |
| `itemCap` | `int` | `0` |
| `manualCapital` | `boolean` | `false` |
| `manualMarket` | `boolean` | `false` |
| `manualTiming` | `boolean` | `false` |
| `maxAge` | `int` | `900` |
| `maxLossGp` | `int` | `0` |
| `maxQuantity` | `int` | `1000` |
| `maxReprices` | `int` | `2` |
| `minMargin` | `int` | `10` |
| `minRoi` | `int` | `0` |
| `minTotal` | `int` | `0` |
| `minVolume` | `int` | `100` |
| `pricingStrategy` | `Pricing` | `Pricing.BALANCED` |
| `repriceStale` | `boolean` | `false` |
| `reserve` | `int` | `0` |
| `restMinutes` | `int` | `5` |
| `riskProfile` | `Pricing` | `Pricing.BALANCED` |
| `showHistory` | `boolean` | `false` |
| `showLifetime` | `boolean` | `true` |
| `showSession` | `boolean` | `true` |
| `smartWaiting` | `boolean` | `false` |
| `staleMinutes` | `int` | `15` |
| `useResearchData` | `boolean` | `false` |
| `volatility` | `int` | `0` |
| `waitMinutes` | `int` | `5` |

## Regression suite inventory

All 133 historical suite filenames retained. Added: `ClientSessionTest.java`, `PresentationSnapshotTest.java`, `SidebarLifecycleTest.java`. Current 136 suites:

- `AdaptivePolicyTest.java`
- `AllocationCoverageTest.java`
- `AutomaticPaperStartupTest.java`
- `AutomaticReviewTest.java`
- `AutonomousResearchTest.java`
- `BankIntegrityTest.java`
- `BankSaleTest.java`
- `BasketStressTest.java`
- `CapitalDashboardTest.java`
- `CapitalRecoveryTest.java`
- `CapitalRiskTest.java`
- `CapitalTest.java`
- `ClientSessionTest.java`
- `CompatibilityTest.java`
- `ContinuousPaperTest.java`
- `DashboardPreviewTest.java`
- `DashboardRuntimeTest.java`
- `DashboardTest.java`
- `DelayedRecoveryTest.java`
- `DisconnectRecoveryTest.java`
- `DiscoveryFeedTest.java`
- `DiscoveryRetentionTest.java`
- `EnduranceTest.java`
- `ExchangeReturnTest.java`
- `ExecutionCalibrationTest.java`
- `ExecutionJournalTest.java`
- `ExecutionPaceTest.java`
- `ExecutionPanelTest.java`
- `ExecutionReceiptTest.java`
- `ExecutionRegimeTest.java`
- `ExecutionWindowTest.java`
- `ExposureEvidenceTest.java`
- `FeedHealthTest.java`
- `FeedReleaseTest.java`
- `FireRuneCapitalTest.java`
- `FreeMarketSelectionTest.java`
- `FundingAuditTest.java`
- `HardeningTest.java`
- `HoldBankTest.java`
- `HoldRecoveryTest.java`
- `HoldSchedulerTest.java`
- `HotUnloadIntegrationTest.java`
- `IndependentBuySlotTest.java`
- `IndependentRecoveryTest.java`
- `IntelligenceTest.java`
- `InterruptedCollectionTest.java`
- `ItemRecoveryTest.java`
- `JournalFaultTest.java`
- `JournalGuardTest.java`
- `JournalIntegrityTest.java`
- `LegacyRecoveryTest.java`
- `LiveSelectionTest.java`
- `LongSessionTest.java`
- `MarketAnalysisTest.java`
- `MarketCalibrationTest.java`
- `MarketEvidenceTest.java`
- `MarketIntelligenceTest.java`
- `MarketRecoveryTest.java`
- `MarketSegmentTest.java`
- `MarketTapeTest.java`
- `MarketTest.java`
- `MembersPriorityTest.java`
- `MonthSessionTest.java`
- `MultiSlotTest.java`
- `OccupiedReviewTest.java`
- `OfferLifecycleTest.java`
- `OfferRestorationTest.java`
- `OfferTimingTest.java`
- `OfflineRestTest.java`
- `OfflineUrgencyTest.java`
- `OpportunityReplayTest.java`
- `OrphanRecoveryTest.java`
- `PaperMigrationTest.java`
- `PaperStrategyTest.java`
- `PaperSwitchTest.java`
- `PortfolioBudgetTest.java`
- `PortfolioHistoryTest.java`
- `PortfolioOptimizationTest.java`
- `PortfolioReturnsTest.java`
- `PortfolioSimulationTest.java`
- `PortfolioTest.java`
- `PresentationSnapshotTest.java`
- `ProfitDashboardTest.java`
- `ProtectedSaleTest.java`
- `PublicationDelayTest.java`
- `PurchasedReviewTest.java`
- `QuietMarketRecoveryTest.java`
- `RecentStrategyTest.java`
- `RecoveryCapacityTest.java`
- `RecoveryCapitalTest.java`
- `RecoveryIsolationTest.java`
- `ReportingTest.java`
- `ResearchAllocationTest.java`
- `ResearchControlsTest.java`
- `ResearchDraftTest.java`
- `ResearchIntegrityTest.java`
- `ResearchOverlapTest.java`
- `ResearchRestartTest.java`
- `ResearchSettingsLifecycleTest.java`
- `ResearchSignalTest.java`
- `ResearchStoreTest.java`
- `ResearchTest.java`
- `ResourceBoundsTest.java`
- `ReviewScheduleTest.java`
- `RiskBreadthTest.java`
- `RiskFeedTest.java`
- `RiskFeedbackTest.java`
- `RiskModelTest.java`
- `RiskPanelTest.java`
- `RiskStoreTest.java`
- `ScannerRiskTest.java`
- `SecondaryScanTest.java`
- `SessionPolicyTest.java`
- `SettingsIsolationTest.java`
- `SharedPaperBudgetTest.java`
- `SharedRefundTest.java`
- `SidebarLifecycleTest.java`
- `SimultaneousReceiptTest.java`
- `SlotFairnessTest.java`
- `SmartLogoutTitleTest.java`
- `SmartSessionTest.java`
- `StandaloneFlipperJournalTest.java`
- `StartupRecoveryTest.java`
- `StrategyAdaptationTest.java`
- `StrategyEvaluationTest.java`
- `StrategyIntegrationTest.java`
- `StrategyPanelTest.java`
- `StrategyStoreTest.java`
- `ThinOpportunityTest.java`
- `TickPricingTest.java`
- `TradeTest.java`
- `TransactionRecoveryTest.java`
- `UpgradeLedgerTest.java`
- `VirtualGpTest.java`
- `VolumeRecoveryTest.java`
- `WithdrawalCommitTest.java`

## v4.7.15 validation checkpoint

PR #600 merged at `4c831f7e5a07a4dc4c8e44c0ec4eda7a7842af13`. Local candidate `773a3869ada72318af4df654ee925722b9a82204`, published candidate `7184b0e9bc589682b5e2cdca8262ede85850388e`, identical tree `32b910f9d8e8dcdb748b3c76367ca084663bc7ac`.

Dependency SHA-256:
- Microbot 2.6.74: `5c9506001f64cba0f04ef51681a5ac43471f247bd66717824d286f58abc03122`
- Source Loader 2.3.3: `e20197bab8fc48d3010b3d82cdafc8e8d173f5e7627cbcc87aea1c65a8c60d5c`

From repository root, with local paths to the actual dependency JARs:

```sh
python kspstandaloneflipper/tools/validate.py --microbot /path/to/microbot-2.6.74.jar --loader /path/to/KSP_Source_Loader-v2.3.3.jar --out /path/to/validation-dist
```

Java 11 compilation, 136 regression suites, ValidationIsolationProbe, DebugProbe, packaging: exit 0. Workflow 49420179949 completed/skipped, not a CI pass. Live qualification remains outstanding.
