# KSP Standalone GE Flipper — Development Roadmap

> Repository: [KSPOG/ksppluginsrelease](https://github.com/KSPOG/ksppluginsrelease) · Branch: `dev` · Plugin: `kspstandaloneflipper`
>
> Historical handoff baseline: **v4.7.7** · Latest merged recovery baseline: **v4.7.49** ([PR #635](https://github.com/KSPOG/ksppluginsrelease/pull/635)); verify current repository state before implementation.
>
> Qualification targets: Microbot **2.6.74**, KSP Source Loader **2.3.3**, Java **11**.

## 1. Purpose and operating contract

Complete outstanding reliability, accounting, recovery, statistics, UI, research, diagnostics and release qualification work. This is an implementation and diagnostic objective, not a planning-only exercise. Preserve validated functionality and existing user data. Prefer coherent, tested changes over repeated small updates.

The original historical baseline was v4.7.0, PR #586, commit `33aa49e44ce2739b43744ec3cbd95fcc42a331df`, with 133 regression suites and 37 configuration keys. These are historical references, not verified current counts. The reported v4.7.7 version, latest merge, dependencies and inventories must be reconciled in M00 before further changes. Do not roll back to the historical baseline.

### Browser Agent usage

This document is designed for GitHub-hosted retrieval, not attachment upload. Allow `https://github.com` in Browser Sites if necessary. After the file is committed, open its actual path on `dev`; read the index and the active milestone sections only. If section links do not limit the browser's extracted text, retrieve smaller relevant source ranges through the repository integration where supported. Browser Sites permission does not itself establish repository write access or automatic navigation. Do not assume unavailable capabilities.

Use the existing GitHub integration or authorized repository tools for changes. Do not repeatedly transmit the entire document, full logs, source trees or previous conversation history. Maintain a small rolling checkpoint, and persist evidence in this document or an existing equivalent repository tracker. A fresh conversation can resume from the latest verified repository state and checkpoint. No attachment support is required.

## 2. Master milestone index

All checkboxes start unchecked because this handoff is not a repository audit. Reconcile prior implementation evidence instead of rebuilding completed features. Stable release qualification is M18; its prerequisites are M00–M17 (not M18 itself).

| ID | Milestone | Initial status |
|---|---|---|
| [M00](#m00--baseline-verification) | Repository and baseline verification | COMPLETE |
| [M01](#m01--opportunity-selection) | Opportunity selection reliability | UNVERIFIED |
| [M02](#m02--capital-and-accounting) | Capital and accounting integrity | UNVERIFIED |
| [M03](#m03--hold--recover) | Hold & Recover completion | UNVERIFIED |
| [M04](#m04--client-session-lifecycle) | Client session lifecycle and reset | UNVERIFIED |
| [M05](#m05--persistent-statistics) | Persistent statistics and historical performance | UNVERIFIED |
| [M06](#m06--paper-trading) | Paper trading realism | UNVERIFIED |
| [M07](#m07--research-and-market-data) | Research and market data reliability | UNVERIFIED |
| [M08](#m08--lifecycle-reliability) | Plugin lifecycle reliability | UNVERIFIED |
| [M09](#m09--unified-ui-architecture) | Unified UI state architecture | UNVERIFIED |
| [M10](#m10--complete-dashboard-redesign) | Complete Dashboard redesign | UNVERIFIED |
| [M11](#m11--complete-side-panel-redesign) | Complete Side Panel redesign | UNVERIFIED |
| [M12](#m12--configuration-layout-overhaul) | Configuration Layout overhaul | UNVERIFIED |
| [M13](#m13--overlay-redesign) | Complete Overlay redesign | UNVERIFIED |
| [M14](#m14--logging-and-diagnostics) | Structured logging and diagnostics | UNVERIFIED |
| [M15](#m15--performance-optimization) | Performance optimization | UNVERIFIED |
| [M16](#m16--integration-and-fault-injection) | Integration and fault-injection testing | UNVERIFIED |
| [M17](#m17--documentation) | Documentation and usability | UNVERIFIED |
| [M18](#m18--stable-release-qualification) | Stable release qualification | UNVERIFIED |

Suggested sequencing: M00 → M02–M05 → M01/M06–M08 → M09 → M10–M13 → M14–M15 → M16–M18. Address confirmed critical defects first; combine related work and advance independent tasks when blocked. This order is guidance, not a reason to postpone independent improvements.

### Verified checkpoint — 2026-12-13

- v4.7.10 merged via [PR #595](https://github.com/KSPOG/ksppluginsrelease/pull/595), merge `e2faf0ae2a73f4c84614c5f63842c0001f5954db`. Local validation: 135 suites, ValidationIsolationProbe and DebugProbe passed; exit 0. Seven reconstructed blobs and complete tree `f6dce15c867a0dc57ed8d5e4add8c9c8ac6574ee` matched local validated commit `4223e87fbcab90d509beb2fefbcedb22b421f769`. Post-merge workflow 49156857130 skipped, not passed.
- Actual dependencies: Microbot 2.6.74 SHA-256 `5c9506001f64cba0f04ef51681a5ac43471f247bd66717824d286f58abc03122`, Source Loader 2.3.3 SHA-256 `e20197bab8fc48d3010b3d82cdafc8e8d173f5e7627cbcc87aea1c65a8c60d5c`. Java 11 class major 55 and 37 config keys verified. Reproduce with `python kspstandaloneflipper/tools/validate.py --microbot <jar> --loader <jar> --out <directory>`.
- M05: classification reconciliation, eligible mean/weighted ROI, undefined ROI, win-rate denominator and UTC yearly reporting verified by CapitalDashboardTest, ReportingTest, DashboardTest and ProfitDashboardTest. Historical GP totals retained; real historical discrepancies and broader migration remain unverified.
- Prior [PR #594](https://github.com/KSPOG/ksppluginsrelease/pull/594) v4.7.9 advanced M04/M05/M08/M10: process clock, settlement attribution, separate session/lifetime charts, account presentation invalidation and dismissal preservation. Live Observer connectivity confirmed; installed candidate version and live restart/account-switch behavior not verified.
- v4.7.11 merged via [PR #596](https://github.com/KSPOG/ksppluginsrelease/pull/596), merge `b38153c702e553c49d23953090aaca08ef5032d6`. Local validation: 136 suites plus ValidationIsolationProbe and DebugProbe passed; exit 0. All ten reconstructed blobs and complete tree `25d09f7a4e6ae3880c78a7f7438d389cd27e32d0` matched the validated local commit. Post-merge workflow 49159794643 skipped, not passed.
- M09 partial: immutable sidebar/overlay snapshots, shared formatting, unavailable-account sanitization, dashboard balance capture before EDT rendering; PresentationSnapshotTest and SidebarLifecycleTest passed. Full dashboard snapshot integration, diagnostic consistency and live cross-interface checks remain outstanding.
- v4.7.12 merged via [PR #597](https://github.com/KSPOG/ksppluginsrelease/pull/597), merge `e8cd03829fdcf04ef15a77f0397da861e3221d2e`. Local validation: 136 suites plus ValidationIsolationProbe and DebugProbe passed; exit 0. Seven reconstructed blobs and complete tree `e9e407e0c3313565d456956de43e46996441913d` matched validated local commit `fa3ff871be53c113cd70fcc848b48b44d85e837e`. Post-merge workflow 49161700379 skipped, not passed.
- M09/M10 partial: dashboard financial KPIs and balances now consume the same immutable presentation snapshot as sidebar/overlay; historical rendering no longer overwrites live financial KPIs. Sidebar diagnostics use captured market, journal, recovery and blocker fields. Expanded PresentationSnapshotTest passed. Full cross-interface consistency, visual redesign, freshness and live account lifecycle qualification remain outstanding.
- v4.7.13 merged via [PR #598](https://github.com/KSPOG/ksppluginsrelease/pull/598), merge `f94c776fc4024a1857420e5a9e87a4ee2315b448`. Java 11 validation against actual Microbot 2.6.74 and Source Loader 2.3.3: 136 suites plus ValidationIsolationProbe and DebugProbe passed; exit 0. All seven reconstructed blobs and complete tree `fa188570fac2ddbea36d58ea63fb44e79094f17b` matched validated local commit `aee494d493c5d0e45793b516011f5501bf6a9e0e`. Post-merge workflow 49378936528 skipped, not passed.
- M10–M13 partial: eight functional dashboard views now use left-side scrollable navigation; sidebar exposes managed exposure, unresolved value and utilization; configuration labels and section order clarified with original keys and defaults retained; overlay includes version, available/committed capital and optional lifetime profit. DashboardPreviewTest and SidebarLifecycleTest passed. Remaining functional views, detailed layout requirements and live visual qualification outstanding.
- v4.7.14: PR #599 merged at 84961c070b6fac09296bc2a2d91315faee2af832. Shared session/lifetime settlement counts, explicit unavailable states, visible dashboard metrics, sidebar and overlay updates; managed exposure correctly labeled. Local commit 89a1401c2c7f1d82ccec17d208746143743dcae9 and published commit c155429c2998ebae834a6708f0d81c7bde72035f match tree 3184cd3e68eba1768174f727391e64fa3de32794. Java 11 validation against actual dependencies passed 136 suites plus both probes (138/138); 37 configuration keys preserved. Post-merge workflow: 49408700740 completed/skipped. M09–M13 partial; recovery-specific valuation, further dashboard views and live qualification outstanding.
- v4.7.15: PR #600 merged at 4c831f7e5a07a4dc4c8e44c0ec4eda7a7842af13. System Health dashboard view shares presentation snapshots; verified EDT refresh, disposal and unavailable-state regression. All 136 suites and both probes passed (138/138), 37 configuration keys preserved, exact published tree match. Workflow 49420179949 completed/skipped.
- v4.7.16: PR #601 merged at a61c43b92ea16f0944c71078a76f85fd785ad64d. M02/M03/M10 partial: immutable recovery valuation, remaining cost and collected proceeds, recorded stock location, target, age, estimated net value and unrealized P/L; stale/missing prices remain unavailable. Dedicated Hold & Recover view with EDT refresh, lifecycle cleanup and account invalidation. All 137 suites and both probes passed (139/139), 37 configuration keys preserved, exact published tree match. Workflow 49430240959 completed/skipped. Outstanding: live stock reconciliation, active recovery history, valuation coverage and full dashboard qualification.
- v4.7.17: PR #602 merged at cee7cada28eb2304d29e2b055792e24c488a9c77. M02/M03/M09/M10/M11 partial: recovery valuation coverage and covered cost, oldest holding, acquisition price and original cost, partial-sale quantities, transaction identity, quote age and diagnostic status. Shared overview/sidebar metrics keep estimated unrealized P/L separate from realized profit and avoid duplicate exposure. Recovery table refresh updates changed cells. Full local Java 11 validation against Microbot 2.6.74 and Source Loader 2.3.3: 137 suites and both probes passed (139/139); 37 configuration keys preserved. Published and merged tree 7a460cd7cea0983fcd4a83623a9d617893644e99 exactly matches validated local commit 4112ac351370d2552bd75e4495862613d48e1260. Workflow 49441131322 completed/skipped. Outstanding: live stock reconciliation, active recovery history, numeric recovery table sorting, broader portfolio/analytics views and live qualification. No additional full milestone completed.
- v4.7.18: PR #603 merged at 99c695bc29533ccf15c62c4b043529d4df926ab9. Partial REVIEW mitigation: evidence-sensitive 60-second retry deferral, independent receipt scheduling regression, bounded sale confirmation and guarded recovery matching. Local validation exited 0 with exact baseline dependency hashes; release JAR and ZIP generated. Exact suite count not independently recovered from truncated output. Merged tree ac92a5da52d182426ca20610c07a651535e7f9b6 matches validated local tree. Workflow 49452919462 completed/skipped, not a CI pass. Full incident reproduction, remaining regression cases and live qualification outstanding; no additional full milestone completed.
- v4.7.19: PR #604 merged at 7e4b5a6307d787c0e70b502109344577ef43fa6e. REVIEW lifecycle cleanup removes obsolete matching deferrals; five deterministic regression scenarios cover account changes, position updates, lifecycle reset, clock rollback and removal. Local validation: 137 suites and both probes passed (139/139); Java 11 and original configuration keys verified. Merged tree c3343b0830aedb982ae957918d1b84f587e6f4bc matches validated local tree. No pre-merge CI checks reported; post-merge workflow 49454048438 completed/skipped. Observer health and status returned HTTP 404; live qualification and full incident reproduction remain outstanding. No additional full milestone completed.
- v4.7.20: PR #605 merged at 48211f19e62bfa1e169272ca354fed56bbf1529b. M10 partial: numeric sorting across 12 recovery table columns (signed GP, decimal acquisition prices, quantities, quote ages and durations), sorting on updates and deterministic Swing regression coverage. Ascending unavailable values sort last; descending reverses this order. Local validation: 137 suites and both probes passed (139/139), including compatibility. Merged tree da746c473f8d912f8effa22c864f2ddcc1f0058e matches validated local tree. No pre-merge CI checks reported; post-merge workflow 49456674257 completed/skipped. Historical recovery presentation and live qualification remain outstanding. No additional full milestone completed.
- v4.7.21: PR #606 merged at b8f2ac55843190d70e0719cd470f893cec269d9d. M09/M10 partial: read-only recovery history derived from latest authoritative journal records, typed sortable columns, separate parked/history navigation, generation-guarded EDT updates and lifecycle disposal. Completed, parked, relisted, archived and ordinary transaction regression cases plus dashboard preview coverage. Missing historic hold timestamps explicitly unavailable; no journal schema or accounting changes. Local validation: 137 suites and both probes passed (139/139), including compatibility. Merged tree 6ede322c62318456bb21627c6566cc2ecca6fb17 matches validated local tree. No pre-merge CI checks reported; post-merge workflow 49458922066 completed/skipped. Portfolio analytics and live qualification remain outstanding. No additional full milestone completed.
- v4.7.22: PR #607 merged at ca366ae57db244a9bc10b2526dae7c753fde0f11. M09/M10 partial: dedicated Performance Analytics view, 40 combined time/membership scopes (including 90 days), classified realized gains/losses, profit factor, realized drawdown and known-fee coverage, generation-guarded publication and lifecycle disposal. Local validation: 137 suites and both probes passed (139/139) after one MonthSessionTest timeout on unchanged test settings. Merged tree 879d93aaba0195d3f074961e5692b960b8d0b0f7 matches validated local tree. No pre-merge CI checks reported; post-merge workflow 49461582745 in_progress/null. Portfolio allocation, custom date ranges and live qualification remain outstanding. No additional full milestone completed.
- v4.7.23: PR #608 merged at 6d76667c103135657a737e73e7ed01ea727b83f6. M09/M10 partial: dedicated Portfolio view with capital allocation and sortable item concentration, immutable account-verified exposure snapshots, overlapping commitment disclosures, recovery valuation coverage, and account invalidation/restoration tests. Full portfolio market valuation remains explicitly unavailable; risk concentration is journal-backed, not market value. Local Java 11 validation against Microbot 2.6.74 and Source Loader 2.3.3: 137 suites and both integration probes passed (139/139). Merged tree 994203cd5ad570fbdbfdc1c9042c7f6d5d44fa72 exactly matches validated local tree. No pre-merge CI checks reported; post-merge workflow 49463680601 completed/skipped. Custom date ranges, complete asset valuation and live qualification remain outstanding. No additional full milestone completed.
- v4.7.24: PR #609 merged at d2e4950175c42d266164ee31b51b785b59b0bc44; custom inclusive UTC reporting ranges, membership filters, mean/cost-weighted ROI, duration coverage, best/worst item aggregation and sortable completed transactions. Java 11 validation against actual Microbot 2.6.74 / Source Loader 2.3.3: 137 suites and both integration probes passed. Exact validated tree 9a46cf0aa59161a22daf867b0c9349a9ec146971. M09/M10 advanced, not complete; dedicated interactive lifecycle coverage and live qualification remain outstanding. No PR checks were reported before merge.
- v4.7.25: PR #610 merged at 551b28679d38109322f23d7aa178849c11d5be1c; dedicated Market Intelligence and Paper Trading views with sortable observations and virtual strategy accounting, duplicate publication suppression, unchanged reporting snapshot optimization and interactive UTC reporting lifecycle tests. Java 11 validation against actual Microbot 2.6.74 / Source Loader 2.3.3: 137 suites and both integration probes passed. Exact validated tree ae32a4029f9da25ebc7a903d4f11b75fadaf4dbe. No mandatory or reported PR checks before merge; push workflow 49468327981 skipped. M09/M10 advanced, not complete; full EDT benchmarking, market analytics scaling, portfolio valuation and live qualification remain outstanding.
- v4.7.26: PR #611 merged. Dedicated Risk Management, Activity & Logs and Settings views; bounded account-scoped observed activity, duplicate suppression and market observation caching; dashboard navigation and invalidation regression coverage. Java 11 actual Microbot 2.6.74 / Source Loader 2.3.3: 137 suites and both integration probes passed (139/139). M09/M10 remain partial: activity is not a persistent client log, settings are read-only, full EDT benchmarking and live Observer qualification remain outstanding.
- v4.7.27: PR #612 merged; collapsible accessible sidebar sections, Paper Trading and Risk Management configuration grouping with all 37 keys and defaults retained, and verified recovery cost overlay. Java 11 validation against Microbot 2.6.74 and Source Loader 2.3.3: 137 suites and both integration probes passed (139/139). Exact validated tree confirmed. M11–M13 advanced but incomplete; live visual qualification remains blocked by Observer HTTP 404.
- M00 complete: [baseline audit](docs/BASELINE_AUDIT.md) records historical changes, exact configuration and suite inventories, dependencies, architecture gaps and reproducible validation. 1/19 milestones. M09–M14 partial; remaining dashboard views and live qualification outstanding.


## 3. Development and validation workflow

1. Verify repository HEAD, current version, open PRs and existing milestone evidence.
2. Observe the client and inspect relevant logs where available; establish a reproducible defect or concrete requirement and root cause.
3. Implement a targeted correction using the existing architecture; add deterministic regression coverage.
4. Compile only the required plugin and dependencies against actual supported dependencies, targeting Java 11; run existing and new regression suites plus KSP Debug integration checks.
5. Update documentation and milestone evidence; increment version appropriately, commit and create a descriptive PR targeting `dev`.
6. Merge only after mandatory checks pass; verify the merge commit and that the validated plugin source matches the merged implementation. Revalidate relevant changes introduced during merge if necessary.
7. Where available, observe the refreshed Source Loader version and compare behaviour against prior observations. Record real visual evidence for UI changes.
8. Continue from the latest verified state without unnecessary intermediate approvals. If an operation fails, investigate, correct and rerun affected checks; report genuine unresolved blockers and continue independent work.

Never claim unperformed work, successful compilation, test results, visual validation, merge or live stability. Synthetic tests alone do not prove live reliability. Never merge failing or unvalidated implementations. Use isolated fixtures and simulated observations for fault injection; do not intentionally cause real losses or submit real offers solely for testing or research. Do not introduce detection avoidance, authentication bypasses or destructive historical resets. Preserve existing configuration keys, saved values, journals and validated functionality; document and test any necessary backward-compatible migrations. Do not substitute mocks for actual dependencies and claim full compatibility.

### Read-only live observation

Use KSP Microbot Observer MCP on port `8079` with the configured authentication mechanism, if exposed by the environment. Available tools in the supplied objective: `client_health`, `client_state`, `client_inventory`, `client_bank`, `client_skills`, `client_widgets`, `client_widget_search`, `client_scripts`, `client_flipper_status`, `client_snapshot`, `client_dialogue`, `client_observe`.

Inspect runtime state, current version, connectivity, inventory GP, available bank data, existing offers, accounting, recovery, statistics, research, paper trading, worker activity, data freshness, blocking conditions and relevant logs. Inspect interfaces only if actual screenshots or suitable capabilities are available. Never expose tokens, credentials or sensitive account information; do not interact with the game through the Observer. Treat temporary disconnects as missing evidence, not proof of process termination. Avoid repeated unchanged observations. Record unavailable tools or fields explicitly.

## 4. Detailed milestones

### M00 — Baseline verification

- [x] Verify `dev` HEAD, current version, latest merged PR and actual plugin directory; inspect changes from v4.7.0 through v4.7.7 and any newer versions.
- [x] Review related open PRs, branch conflicts and existing roadmap evidence; preserve previously validated changes.
- [x] Recover actual Microbot and Source Loader dependencies; verify Java 11 source, API and bytecode compatibility where possible. Document any verified newer dependency baseline before adopting it.
- [x] Inventory all current configuration keys, types, defaults and regression suites; compare with the historical counts of 37 and 133.
- [x] Audit accounting, transaction journal, recovery, statistics, research, worker and UI architecture; identify existing implementations and genuine gaps.
- [x] Establish reproducible plugin-only compilation and validation baseline, recording commands, versions and results.

Evidence: [Baseline audit](docs/BASELINE_AUDIT.md), PR #600 and verified local Java 11 validation. M00 complete; this does not certify live behavior.

### M01 — Opportunity selection

- [ ] Investigate excessive `ITEM_RISK` and `FLOW` rejections using actual evidence; verify price deviations, liquidity, hourly data availability, secondary scans and scoring consistency.
- [ ] Verify market freshness, missing/incomplete information and explicit eligibility reasons, including F2P and Members classification.
- [ ] Verify existing minimum-profit and fee calculations, duplicate prevention, capital restrictions and optional research restrictions when disabled.
- [ ] Provide precise rejection diagnostics distinguishing insufficient capital, unavailable/stale data, insufficient evidence, legitimate restrictions, transaction conflicts and internal errors; aggregate repetitive messages.
- [ ] Preserve legitimate profitability and risk requirements; do not weaken them merely to fill slots. Add regression and applicable integration evidence.

### M02 — Capital and accounting

- [ ] Reconcile verified inventory GP, available capital, committed and reserved GP, acquisition costs and remaining stock cost; distinguish unknown balances from zero.
- [ ] Reconcile partial purchases/sales, outstanding versus collected proceeds, cancellations, fees and realized/unrealized profit. Uncollected proceeds are not available cash.
- [ ] Collect completed GE offers through the main GE widget's global **Collect** control, selecting **inventory** as the destination instead of opening each offer's individual Offer Status widget. Inspect the actual Microbot/RuneLite widget implementation and IDs; verify the action against the active GE interface before dispatch. Reconcile every affected managed offer and its inventory/coin receipt, preserve unrelated/manual offers, and handle insufficient inventory capacity or ambiguous collection evidence without losing journal state.
- [ ] Prevent double-counting holdings, acquisition costs and transactions across inventory, bank, recovery and active offers; verify account isolation and manual account activity reconciliation.
- [ ] Verify existing concentration limits, daily loss limits, adaptive restrictions and duplicate item prevention. Represent supported GE slots independently using verified account capacity (historical objective: three F2P/eight Members; verify actual runtime capacity).
- [ ] Passive recovery holdings must not occupy slot reservations unless associated with an actual active offer.
- [ ] Document shared metric definitions, cost-basis allocation, gross/net proceeds, fee handling, profit and ROI denominators. Add deterministic accounting and integration tests.

#### Critical regression — global collection stalls after partial batch settlement (v4.7.49)

User-reported Source Loader logs: 218 production sources compiled in 2401 ms for merge `0d5189e126`; v4.7.49 started at 21:12:01. At 21:12:13 Eternal boots recovered REVIEW → HELD (1 item, cost 3,911,697 GP). At 21:12:20 global widget 30474246 collected two offers: Dragonfire shield (item 11284, one purchased, cost 2,553,279 GP) and item 5295 (118 purchased, 45 sold, cost 2,715,888 GP; transaction 789d7c33-49c8-463a-95b1-3ee7eab24d97). At 21:12:26 Dragonfire shield reached HELD, with one of two receipts verified; occupied slots fell from five to three, inventory GP remained 8,805,283. From 21:12:27 through 21:13:29 the remaining batch repeatedly reported `Global collection pending - Collection evidence incomplete or inventory capacity insufficient`. Actual returned stock, raw offer sale value, inventory capacity and collection destination evidence for the second leg are not fully established. This confirms a persistent pending-batch regression, not a proven monetary loss or a proven identical root cause to the prior Chaos/Death/Sapphire incident.

- [ ] **Critical priority:** reproduce and correct this partially settled batch deadlock before further feature development. Inspect GlobalCollection.verifiedSubset/live/expand/pendingBlocker, StandaloneFlipperScript.globalCollect, journal replay, normalized noted/unnoted stock and sale receipt evidence; distinguish absent offer, delayed stock, delayed/zero GP, already credited partial fills, bank delivery and genuinely missing evidence.
- [ ] Preserve the settled shield receipt and the recovered boots; reconcile the remaining 73 units and attributable proceeds only when supported by evidence. Do not retry a dispatched global collection against vanished offers, infer a sale from disappearance, erase the journal or manufacture GP. Persist unresolved residuals in a detached recovery state where safe so an incomplete old batch cannot indefinitely monopolize independently verifiable work.
- [ ] Report exact per-leg blocker, expected/observed stock and GP, remaining batch members and actual capacity instead of the generic evidence/capacity status. Validate global Collect to inventory exclusively; no individual-slot collection fallback or bank collection.
- [ ] Reproduce both reported accounts in deterministic regression fixtures, including one settled sibling, vanished remaining offer with no GP change, delayed delivery, prior partial sale credits, normalized noted stock, restart and subsequent independent collection. Require full regression and actual Java 11 dependency validation before merging; record live confirmation separately.

#### Outstanding global collection and accounting qualification (v4.7.49 baseline)

- [ ] Complete universal receipt reconciliation for partial buys, fixed purchase refunds, completed/partial/cancelled sales and returned stock; account for concurrent partial-fill collections without assigning the same GP twice.
- [ ] Support price-improved proceeds and actual per-item GE tax evidence, including ambiguous distributions; settle only independently provable amounts and retain disputed residuals.
- [ ] Expand batches after a subset has settled, retain original checkpoint identity and settled siblings, and reconcile manual collection, legacy receipts and interrupted batch preparation/dispatch without duplicate credits.
- [ ] Verify noted/unnoted and stackable inventory quantities, actual collection capacity and GP stack limits; use only the global Collect-to-inventory widget for managed collection and preserve unrelated/manual offers.
- [ ] Make multi-receipt journal transitions crash-safe and idempotent; isolate unresolved monetary evidence from independently verified new receipts without silently rebasing or releasing disputed funds.
- [ ] Keep quarantined cost reserved until evidence supports recovery or explicit reconciliation; distinguish missing stock, unrealized loss, realized loss, cash received and unknown outcome.

### M03 — Hold & Recover

- [ ] Preserve persistent recovery records, original purchase price, remaining quantities, remaining acquisition cost, partial sales and duration.
- [ ] Reconcile inventory-held, bank-held and actively offered stock; restore interrupted transactions and outstanding proceeds without duplication.
- [ ] Verify current valuation freshness, existing recovery targets, unrealized profit/loss and exposure limits. Show unknown/stale valuations explicitly.
- [ ] Keep passive recovery positions separate from active-offer scheduling/reservations; investigate repeated cancellation loops and recovery diagnostics.
- [ ] Verify restart restoration, journal integrity and regression/integration scenarios. Do not assume prices will recover or conceal losses.

#### Priority defect — REVIEW reconciliation loop (v4.7.18)

User-supplied runtime log (15 December 2026 attachment; running plugin version not established): Steel cannonball (#2, 4,794 units) repeatedly reports `Matching offer still present`. At 12:36:59–12:37:18 Dragon arrowtips (#11237, 210 bought, 0 sold, 564,480 GP cost) moves from SELLING through abort/collection, HELD and SELL_INTENT to REVIEW with `Offer identity or cumulative fill mismatch`. Thereafter both items alternate `Matching offer still present` at roughly one- to two-second intervals while the market remains Ready. This confirms a repeated unresolved REVIEW status, not the underlying identity/fill mismatch cause; the supplied excerpt lacks complete offer snapshots and is truncated.

- [ ] Trace the existing review scheduler, offer identity/fill validation, intent generation, cancellation/collection checkpoints and slot ownership using read-only Observer evidence where available. Reproduce the reported sequence in an isolated deterministic fixture, including restart/reload.
- [ ] Correct proven false-positive REVIEW transitions after cancellation/relisting; distinguish stale observations, the prior offer generation, a legitimately matched active offer, a terminal offer with pending receipts and genuinely conflicting/manual offers. Resume tracking only when ownership and cumulative accounting are verified; preserve unresolved conflicts rather than forcing adoption or releasing reservations.
- [ ] Ensure a review awaiting evidence cannot monopolize reconciliation or unrelated slots; bound retries, expose the specific blocker and next review time, and avoid repeated no-progress status/log churn. Preserve cost basis, stock, collected proceeds, journal history and exact-once settlement; never cancel or collect an unverified offer just to clear REVIEW.
- [ ] Add regression coverage for two simultaneous REVIEW entries, abort/collect/relist with unchanged cumulative fills, partial fills, stale snapshots, genuine identity mismatch, delayed receipts, independent slot progress, restart and diagnostic rate limiting. Run the entire existing regression suite and both probes against actual Java 11 dependencies before merging. Record live evidence separately; no intentional real offers solely for testing.

#### Outstanding universal recovery and quarantine (v4.7.49 baseline)

- [ ] Extend missing-stock quarantine beyond fully paid terminal buys to partially filled buys, unresolved refunds, completed/partial sales and cancelled-sale returned stock; use separate stock and monetary evidence rules rather than assuming missing stock is sold.
- [ ] Recover verified banked purchases and quarantined bank stock using fresh inventory/bank observations and attributable stock changes; never claim pre-existing bank stock solely by matching quantity.
- [ ] Persist quarantine and re-evaluate on relevant inventory, bank, offer, account and lifecycle changes; recover exact attributable stock or refunds without duplicating journal entries or cost basis.
- [ ] Bound unresolved record accumulation, retry frequency and capacity accounting; avoid repeated bank sweeps and ensure isolated records do not monopolize unrelated work. Preserve disputed capital and history, including when quarantine limits are reached.
- [ ] Provide evidence-based manual reconciliation for genuinely ambiguous outcomes, with explicit confirmation and no fabricated profit or automatic loss realization.

### M04 — Client session lifecycle

A session is the current RuneLite/Microbot process lifetime for a particular account. A plugin instance is not a client-session identifier. Use a process-lifetime identity supported by the actual runtime that survives plugin classloader replacement; document the mechanism and limitations.

| Event | Current Session | Historical data |
|---|---|---|
| New client process after orderly shutdown | Reset | Preserve |
| New client process after crash/forced termination | Reset | Preserve |
| Source Loader hot reload | Preserve | Preserve |
| Plugin disable/re-enable within the same process | Preserve | Preserve |
| Manual logout/login or existing Smart Logout | Preserve | Preserve |
| Dashboard/Side Panel closure, overlay/config changes | Preserve | Preserve |
| Temporary Observer disconnect | Preserve | Preserve |
| Account switch within a process | Select that account's isolated session | Preserve per account |

- [ ] Implement reliable process-session identity and account-specific state; do not reset merely because plugin startup runs again.
- [ ] On new process, reset session counters, charts and runtime; restore active offers, recovery holdings, original costs, journal, research and virtual positions.
- [ ] On orderly shutdown, flush/finalize applicable records and release resources. Persist important accounting during normal operation so crash recovery does not depend on shutdown hooks.
- [ ] Reconcile after crash, forced termination, OS shutdown, interrupted journal writes or reload; prevent repeated completed-flip and profit attribution.
- [ ] Distinguish client elapsed time, plugin active time, logged-in time and transaction duration; use reliable elapsed-time measurements, handle clock changes and zero denominators. Document which duration each profit/hour metric uses.
- [ ] Validate process restart versus hot reload, disable/re-enable, logout, UI closure, disconnect and account switching; record actual restart evidence where available. Do not mark live validation complete using only fixtures.

- [ ] Verify recovery checkpoints and quarantine across client restart, crash, hot reload and account switches; ensure receipt replay cannot duplicate proceeds or session attribution.

### M05 — Persistent statistics

Preserve the existing completed-flips statistics, including Month UTC, Lifetime, Members, F2P and Unknown. Add a dedicated Current Session row. The supplied screenshot showed 57 completed flips, 51 wins, zero losses, purchases 1,935,036 GP and proceeds 1,981,207 GP, with displayed realized profit +46,171 GP. The difference in counts (57 − 51 − 0 = 6) requires investigation; it is not evidence that six trades were break-even. These are historical screenshot values, not verified current account balances.

| Scope | Definition / reset |
|---|---|
| Current Session | Reset on new client process only |
| Today UTC | Calendar day |
| Week UTC | Calendar week; document boundary convention (Monday 00:00 UTC recommended) |
| Month UTC | Calendar month |
| Year UTC | Calendar year |
| Lifetime | Never automatically reset |
| Members / F2P / Unknown | Historical membership classifications; never automatically reset |
| Custom range | Use verified timestamps and available coverage |

Calendar periods are derived views, not destructive resets. Membership is a separate dimension from time; allow combined filters where supported.

- [ ] Audit existing statistics storage and migrate without loss or duplicate aggregation. Preserve legacy aggregates separately if their individual transactions cannot be reconstructed; document overlap prevention and incomplete history.
- [ ] Implement session and calendar summaries: completed flips, wins, losses, break-even, unclassified, purchases, proceeds, fees, realized GP, mean GP, mean/weighted ROI, profit/hour, buy/sell duration, best/worst item, largest gain/loss and completed recoveries where supported.
- [ ] Verify classification counts reconcile: completed flips = wins + losses + break-even + unclassified. Investigate discrepancies without inventing categories or historical transactions.
  - Automated reconciliation verified in v4.7.10 / PR #595; historical account discrepancy investigation remains open.
- [ ] Distinguish realized P&L from unrealized stock valuation and cash-flow totals. Define mean ROI as the mean of valid individual returns and weighted ROI using aggregate eligible acquisition cost; document fee treatment and excluded/unknown values. Do not present undefined metrics as zero.
- [ ] For cross-session/period transactions, preserve original cost basis. Attribute realized amounts to the documented realization event and completed-flip counts exactly once when completed. Handle partial fills, uncollected proceeds, cancellations and recoveries idempotently; keep event and completion dates distinct.
- [ ] Preserve original verified membership classification across membership changes; define a policy for transactions spanning changes. Unknown remains Unknown unless supporting evidence permits reconciliation.
- [ ] Keep balances, active offers, positions and stock cost persistent; session reset affects counters, not holdings. Verify account isolation, historical migration, crash recovery, UTC boundaries and all scope calculations.
- [ ] Redesign the completed-flips table with readable default columns, optional details, filters and explanations of metric denominators. Avoid excessive horizontal scrolling for essential metrics.

- [ ] Verify quarantined and recovered transactions across lifetime, membership and session scopes; separate unresolved exposure, unrealized loss and evidenced realized outcomes, and never inflate completed flips or profit during recovery or manual reconciliation.

### M06 — Paper trading

- [ ] Verify automatic initialization when enabled and virtual starting capital based on verified inputs where required; preserve existing virtual portfolio across restarts rather than reseeding it accidentally.
- [ ] Verify shared virtual capital enforcement, independent experiments, persistent positions/history and isolated simulated accounting.
- [ ] Document simulated fill assumptions and evaluate available evidence; distinguish simulated fills from observations and actual fills.
- [ ] Verify fee-aware virtual realized/unrealized profit, outstanding stock valuation, virtual ROI and independent session/lifetime statistics. Reset virtual session counters only, not the portfolio.
- [ ] Verify research independence from UI visibility, persistence and regression/integration coverage. Never submit real offers solely for research or testing.

### M07 — Research and market data

- [ ] Verify provider availability, market data freshness/coverage, historical observations, missing hourly data, invalid responses and network failure recovery.
- [ ] Verify research persistence, independent workers, sample sizes, confidence limitations, insufficient evidence and prediction error reporting where measurable.
- [ ] Verify optional research restrictions respect existing configuration toggles; disabled restrictions must not remain unintentionally active.
- [ ] Prevent duplicate requests/workers from UI navigation; distinguish observations, estimates, predictions and unavailable values. Do not imply guaranteed results. Add regression/integration evidence.

### M08 — Lifecycle reliability

- [ ] Audit startup, shutdown, client restart, plugin disable/re-enable, repeated Source Loader reloads and existing manual/Smart Logout states.
- [ ] Verify worker ownership, cancellation, scheduled tasks, listener cleanup, overlays, navigation buttons and stale references after reload.
- [ ] Verify interrupted transactions, journal/statistics restoration, account isolation, configuration changes and network recovery.
- [ ] Keep background services independent of Dashboard/Side Panel/Overlay visibility; disabled or unloaded plugins must release inappropriate active resources.
- [ ] Measure resource cleanup, repeated lifecycle stability and failure recovery. Preserve authentication safeguards; no detection avoidance changes.

- [ ] Integrate receipt/quarantine state with existing Smart Logout: detached historical reviews must not indefinitely block otherwise safe departure, while live submissions, pending monetary receipts and actual cancellation work remain protected. Verify ordinary logout/relogin reconciliation without changing authentication safeguards.

### M09 — Unified UI architecture

```text
Verified plugin services / accounting / journals / session / research
                              |
                   Authoritative runtime state
                              |
                 Immutable presentation snapshot
                              |
        Dashboard | Side Panel | Overlay | Logs | Observer
```

- [ ] Audit existing state sources and reuse the architecture where suitable; no independent accounting inside UI or parallel authoritative stores.
- [ ] Unify financial values, session/lifetime/membership statistics, runtime, status definitions, offer counts, recovery valuations, formatting and freshness.
- [ ] Publish immutable or appropriately synchronized, account-scoped snapshots; invalidate stale account information and explicitly represent unknown, unavailable and loading states.
- [ ] Mutate Swing components on the Event Dispatch Thread (EDT); perform I/O and expensive computations off EDT/client threads. Use incremental updates, bounded refreshes and reusable formatters/components.
- [ ] Prevent duplicate network polling or research workers caused by multiple interfaces; verify interface independence, lifecycle cleanup and cross-interface consistency using tests.

- [ ] Publish shared immutable quarantine count, reserved cost, evidence status and recovery actions; keep missing stock distinct from verified holdings and synchronize Dashboard, Side Panel, logs and Observer.

### M10 — Complete Dashboard redesign

Transform the existing Dashboard into a professional dark desktop trading analytics and diagnostic interface, not just a label/colour update. Preserve validated functionality. Prefer native components and restrained KSP/RuneLite styling, consistent typography, compact KPI cards, accessible status indicators, readable tables, semantic positive/negative/warning colours with text equivalents, and consistent padding. No decorative animations, fake values, oversized cards or placeholder views marked complete.

#### Navigation and views

Use persistent navigation (sidebar or suitable native equivalent), a header/footer with name/version, runtime/status, connectivity, worker health and latest update. Preserve selected views and filters where appropriate.

| View | Required content and functionality |
|---|---|
| Overview | Available/inventory/committed/reserved GP, portfolio valuation, recovery exposure, session/lifetime realized profit, unrealized P&L, profit/hour, ROI, fees, session/lifetime flips, GE slot utilization, activity, blockers, market/research/worker health; profit and allocation charts. |
| Active Offers | Every verified slot; item icon/name/ID, type, requested/filled/remaining quantity, progress, unit/total value, acquisition cost, estimated proceeds/fees/profit, actual realized profit, age/timestamps, transaction ID and state. Distinguish active, partial, awaiting collection, cancelled, reserved, reconciling and empty slots; show verified blockers. Read-only inspection, no separate offer submission UI. |
| Opportunities | Explain existing selection decisions: observed price/volume, fees and margin estimates, freshness, eligibility, rejection reasons, unavailable data and confidence limits; search/sort/filter and expandable diagnostics. |
| Hold & Recover | Count, cost, estimated value, unrealized P&L, exposure, age and oldest position; item/quantity, acquisition price/cost, target, estimated net outcome, reason, status, last valuation, verified storage and history/reconciliation details. |
| Portfolio | Available/committed/reserved GP, inventory/bank/offer/recovery stock, outstanding proceeds, cost basis, valuation, realized/unrealized P&L and allocation by cash, active positions, recovery, item/category concentration; no double counting or simulated balances. |
| Transaction History | Authoritative journal records: ID, item, quantities, average acquisition/sale prices, gross revenue, cost, fees, net P&L, ROI, duration, status, timestamps, opening/completion session and membership. Search/sort/filter, pagination or efficient large-table rendering, expandable details and CSV export. |
| Performance Analytics | Current Session, UTC calendar periods, Lifetime, Members/F2P/Unknown, last 24h/7d/30d/90d and custom ranges where data supports them; combined membership/time filters, completed-flips table, wins/losses/break-even/unclassified, win rate, mean gain/loss, largest gain/loss, profit factor, mean/weighted ROI, drawdown, durations, fees and best/worst items. |
| Market Intelligence | Provider health, last successful update, coverage/freshness, missing data, historical prices/volume, confidence limitations and request failures; item search and chart inspection where supported. |
| Paper Trading | Visually separate simulated capital/positions, fees, valuation, realized/unrealized P&L, ROI, session/lifetime metrics, experiment results, history, charts, assumptions and limitations. |
| Research Lab | Worker status, active/completed experiments, duration, sample sizes, observations, evaluation results, prediction errors/confidence where measured, insufficient evidence and limitations; inspect supporting records. |
| Risk Management | Existing configured limits versus measured item/category/recovery exposure, daily realized losses, drawdown, reserved capital and active restriction/blocking explanations; no silent risk-setting changes. |
| Activity & Logs | Timestamp, severity, category, component, item/transaction/session context, expandable details/stack traces, text search, severity/category filters, auto-scroll and pause scrolling, copy, sanitized export and repeated-event aggregation. Pausing scrolling must not pause services. |
| System Health | Versions, Java runtime, safe session identifier, session/plugin uptime, worker/market/Observer health, journals/statistics, pending tasks, measured CPU/memory/disk/UI refresh, recent exceptions, last request/write and degradation conditions; sanitized export. |
| Settings | Access native configuration and synchronized appearance, layout, default view/period, charts, tables, formatting, diagnostics and refresh preferences where supported; no conflicting second configuration store. |

#### Charts and presentation

- [ ] Establish reusable KPI cards, headers, item icons, status/progress indicators, formatters, selectors, sortable tables, filters, charts and loading/empty/error components.
- [ ] Implement relevant historical realized/session/calendar profit, portfolio value, allocation, capital/slot utilization, fees, transaction frequency/outcomes, drawdown, recovery exposure and item/category/membership performance charts. Use verified history only; unavailable coverage must be visible.
- [ ] Use Java-compatible charting supported by the actual Source Loader; verify new dependencies before adoption. Support time axes, positive/negative values, scaling, legends, tooltips, missing-data handling, incremental refresh and resizing. Appropriate charts include lines, bars, areas, allocation donuts and progress bars.
- [ ] Redesign the M05 completed-flips table with readable default columns and selectable/expandable details; show session and historical scopes clearly. CSV values must match the underlying validated data, not merely rendered strings.
- [ ] Handle initializing, loading, empty, stale, unavailable, unknown, not applicable, actual zero, logout, account change, restoration and error states without misleading placeholders.
- [ ] Support resizing/maximizing/restoring, scroll containers, long names, large GP values, negative results, large histories and window preference persistence. Test applicable 1280×720, 1366×768, 1920×1080, 2560×1440, 3840×2160 and 100/125/150/200% scaling; report only environments actually tested.
- [ ] Implement and validate all 14 views above. Record view-level progress and gaps; a shell or placeholder is not completion.
- [ ] Verify native configuration sync, real/virtual separation, shared snapshot consistency, EDT safety, navigation, repeated open/close, listener disposal, account changes, logout, shutdown, hot reload and resource usage.
- [ ] Capture actual implemented screenshots where possible, complete UI/regression/integration checks and update documentation. Compilation alone does not qualify the redesign.

- [ ] Extend existing Hold & Recover / Transaction History views with quarantined items, total reserved GP, evidence, next review, history and safe manual reconciliation; distinguish missing stock from verified holdings and realized P&L.

### M11 — Complete Side Panel redesign

The native RuneLite/Microbot sidebar is a compact live monitor, not a duplicate full Dashboard.

- [ ] Redesign branding/header with plugin version, current execution status, runtime, activity and market/worker health. Use verified initializing/running/waiting/paused/recovering/researching/logged-out/stopped/degraded/error states as applicable; do not communicate status by colour alone.
- [ ] Provide session profit, profit/hour, session flips, lifetime profit/flips, inventory/available/committed/reserved capital, recovery exposure and unrealized P&L. Separate actual, estimated and virtual values.
- [ ] Render compact cards for every verified GE slot: number, icon/name, offer type, quantity progress, price, age, status and correctly labelled estimated/realized result. Show empty slots and actual blockers where known.
- [ ] Show recovery count, exposure, unrealized P&L, items, duration and activity; link to detailed Dashboard recovery view.
- [ ] Show research/paper status, virtual balances/positions/profit, experiment count, freshness and confidence limitations separately from actual values.
- [ ] Provide bounded recent activity feed with timestamps/severity/category/context, relevant filters, deduplication and sanitized copy functionality.
- [ ] Provide working navigation to Dashboard, Config, Active Offers, Recovery, Performance and Diagnostics where supported; reuse existing controls with accurate lifecycle state.
- [ ] Fit native sidebar widths, avoid horizontal scrolling, support vertical scrolling/collapsible sections, readable spacing and text, long names, large values, tooltips and scaling. Handle unavailable data and initialization.
- [ ] Use shared snapshots, EDT-safe incremental rendering, throttled updates, listener/navigation disposal and account isolation. Validate opening/closing and hot reload; capture actual visual evidence and update documentation.

- [ ] Add a compact quarantine section showing affected items, count, reserved GP and actionable evidence status; link to detailed recovery/reconciliation views without forcing scroll position during updates.

### M12 — Configuration Layout overhaul

- [ ] Inventory every key, group, type, default, range, display label, purpose, dependencies, restart requirements and runtime use. Identify obsolete/duplicate/misleading/disconnected settings.
- [ ] Reorganize native configuration into coherent sections (adjust to actual inventory): General, Trading, Capital Management, Risk Management, Hold & Recover, Session & Statistics, Paper Trading, Research & Market Data, Session & Logout, Dashboard, Side Panel, Overlay, Logging & Diagnostics, Advanced.
- [ ] Improve order, names, descriptions, tooltips, units (GP/time/percentage), enum labels, range validation and dependency explanations; put common settings first. Only use annotations/conditional visibility supported by actual dependencies.
- [ ] Preserve all existing internal group/key IDs, types, defaults and saved profile values unless a necessary migration is documented, tested and backward-compatible. New keys require demonstrated purpose, safe defaults, validation, tests and documentation; no filler settings.
- [ ] Keep display settings (default view/period, visibility, formatting, compact/detailed presentation, charts, tables, refresh/window preferences) separate from execution and accounting; synchronize shared Dashboard and native settings.
- [ ] Automatic session reset is mandatory, not a setting; never add destructive historical resets without explicit authorization. Preserve existing logout preferences without introducing detection avoidance.
- [ ] Verify runtime config events, dependent/disabled features, invalid combinations, restart-required descriptions, no unnecessary service restarts, no duplicate workers and intact journals/statistics across reload.
- [ ] Publish complete configuration reference and illustrated guide; validate saved-value preservation and actual visual layout where available.

### M13 — Overlay redesign

- [ ] Redesign compact in-game layout with centered header, consistent label/value alignment, spacing, dynamic sizing, readable text and semantic status formatting. Handle long status text, large values and different client window sizes; avoid overcrowding.
- [ ] Show applicable plugin name/version, Time Running, Status, Activity, Available Capital, Active GE Slots, Session Profit, Profit/Hour, Lifetime Profit, Session Flips and Recovery Exposure. Additional detail belongs in Dashboard/Side Panel.
- [ ] Verify runtime/session reset rules, accurate slot counts, consistent accounting, stale/unknown handling, valid arithmetic, shared number formatting and cross-interface agreement.
- [ ] Verify visibility settings, registration/removal, account switches, shutdown, repeated hot reload and duplicate prevention; perform actual visual validation where available.

### M14 — Logging and diagnostics

- [ ] Audit logging architecture and standardize existing or equivalent categories: STARTUP, LIFECYCLE, SESSION, STATISTICS, ACCOUNTING, CAPITAL, MARKET, OPPORTUNITY, OFFER, RECOVERY, RESEARCH, PAPER, CONFIG, UI, PERFORMANCE, JOURNAL, ERROR.
- [ ] Meaningful messages identify what happened, why, component, severity, affected item/transaction/slot/session and whether investigation is required. Improve rejection and error summaries; include stack traces where appropriate.
- [ ] Log session creation/restoration/finalization, actual resets, unexpected termination, migrations, deduplication and cross-session reconciliation accurately.
- [ ] Use state-transition logging, aggregation/rate limiting, bounded history, filters, searchable details and sanitized exports. Do not expose credentials, tokens or unnecessary sensitive identifiers.
- [ ] Verify consistency between client logs, Dashboard, Side Panel, Observer, journal, statistics and actual state. Add regression/integration coverage.

- [ ] Log batch membership, receipt identity, expected/observed GP and stock, unexplained residual, quarantine transitions, retry deadline and independent progress using rate-limited structured diagnostics; distinguish missing stock from verified recovery.

### M15 — Performance optimization

- [ ] Measure client thread, EDT, workers, market requests, research processing, snapshot frequency, UI updates, charts, historical aggregation, large journals/tables, memory and disk usage.
- [ ] Optimize demonstrated bottlenecks using incremental aggregation/rendering, bounded caches, pagination, throttling and resource cleanup. Avoid expensive work on EDT/client threads.
- [ ] Verify duplicate request/task/listener prevention, repeated reload disposal and long-running resource behaviour. Record environment, workload and before/after measurements; do not invent benchmarks.
- [ ] Preserve accuracy, required history and diagnostics; run regressions and applicable integration validation.

- [ ] Measure and bound repeated historical-receipt scans, bank checks, quarantine growth and batch reconciliation costs; retain journal evidence and avoid UI/client-thread blocking.

### M16 — Integration and fault injection

Use deterministic isolated fixtures, synthetic observations and fault injection. No intentional real losses or real offers solely for testing.

- [ ] Accounting: zero/unknown/incorrect GP, partial buys/sales, outstanding proceeds, fees, interrupted transactions, duplicate event processing, journal restoration, recovery reconciliation and account changes.
- [ ] Sessions/statistics: new process, orderly shutdown, crash, forced termination, reload, disable/re-enable, logout/login, account isolation, cross-session partial fills, UTC boundaries, membership changes, legacy migration, interrupted writes, historical preservation, classification reconciliation and runtime/profit-hour accuracy.
- [ ] Markets/research: unavailable/stale/incomplete/invalid responses, missing hourly data, insufficient evidence, settings changes and recovery from network errors.
- [ ] Lifecycle: repeated startup/shutdown/reload, worker interruption, listener/navigation/overlay duplication, configuration changes and resource disposal.
- [ ] UI: initialization/disposal, repeated opening/closing, navigation, resizing/scaling, stale accounts, missing data, long names, large/negative values, empty/partial slots, session/lifetime metrics, charts, large histories and EDT safety.
- [ ] Configuration: group/key/type/default preservation, saved values, range validation, dependency handling, ordering and invalid values.
- [ ] Run all applicable existing/new regression suites and KSP Debug integration checks against actual dependencies; record commands, counts, failures, skips and limitations. Validate live/visual behaviour separately where required.

- [ ] Add deterministic receipt fixtures for the Chaos rune refund / Death rune partial sale / Sapphire buy, Eternal boots historical review / Dragonfire shield independent collection, noted stock, partial purchases/refunds, price improvements, multiple concurrent sales, banked stock, manual collection, quarantine limits and restart at every journal checkpoint. Verify no duplicate GP, stock, exposure or profit attribution; run all assertions with Java 11 and actual dependencies.

### M17 — Documentation

- [ ] Update README, illustrated user guide, Dashboard/Side Panel/Overlay instructions and configuration reference, matching the actual implemented UI.
- [ ] Document session identity/reset, calendar boundaries, membership policy, cross-session accounting, historical migration, metric definitions, recovery, simulated accounting and research limitations.
- [ ] Document troubleshooting, sanitized diagnostic exports, compatibility, known limitations, version/changelog and roadmap completion evidence.
- [ ] Use actual screenshots where available, labelled with version/environment; do not present mockups as implemented screenshots. Record missing visual evidence explicitly.

- [ ] Document universal receipt recovery, quarantine eligibility and reserved capital, bank evidence, manual reconciliation, collection destination, legacy migration and troubleshooting; distinguish merged changes from tested/live-verified behavior.

### M18 — Stable release qualification

- [ ] Verify all applicable M00–M17 requirements are completed with supporting evidence; no unresolved critical accounting, reconciliation, statistics, session or resource/lifecycle defects.
- [ ] Verify actual Microbot/Source Loader and Java 11 compatibility, all required regression/integration checks and applicable live observations.
- [ ] Verify historical journal/statistics/settings preservation, crash recovery, cross-session accounting, session reset and Lifetime/Members/F2P/Unknown persistence.
- [ ] Verify all four UI redesigns, shared metrics, configuration sync, visual evidence and resource stability. Do not count unverified mandatory checks as passed.
- [ ] Verify documentation, known limitations, release version, validated PR merge and resulting source/version. Where live verification is required but inaccessible, mark release qualification blocked rather than claiming stable.

- [ ] Require validated closure of critical collection deadlocks, quarantine capacity/recovery, price-improved settlement and crash-safe accounting before stable qualification; verify latest merged source against actual Java 11 dependencies and live observations where available.

## 5. Milestone evidence and progress

Status codes: `UNVERIFIED` (initial state), `PENDING`, `ACTIVE`, `IMPLEMENTED`, `TESTED`, `LIVE_VERIFIED`, `DONE`, `BLOCKED`. Automated and live/visual evidence are distinct; a milestone is `DONE` only after all applicable acceptance criteria pass and validated source is merged. Existing implementation can be credited after verification. Reopen regressions and preserve prior evidence. Document genuine non-applicability rather than silently skipping mandatory checks.

For each completed requirement record milestone/subtask, version, PR, merge commit, relevant files, tests and results, live/visual evidence where applicable, remaining limitations. Store detailed evidence in the repository, not repeated in every agent message. Avoid unnecessary commits solely for unchanged status.

Overall milestone progress = verified `DONE` milestones / 19 × 100. Checklist progress = verified applicable completed items / total applicable items × 100. Do not count partial milestones as completed. No current completion percentage is asserted by this initial handoff.

### Rolling checkpoint format

Replace the previous checkpoint with the latest verified state; keep under approximately 2,000 characters where practical. Do not use example values as evidence. Include concise pointers to relevant commits or repository sections instead of repeating source or log histories.

```text
[KSP_CHECKPOINT]
Version:
PR:
Commit:
Merge:
Tests:
Integration:
Live/Visual:
Done:
Active:
Pending:
Blocked:
Fixes:
Remaining:
Next:
Progress: <verified DONE count>/19
[/KSP_CHECKPOINT]
```

Progress reporting is not a stopping condition. Continue independent work where possible, within available tools and execution limits. Stop when release qualification succeeds or genuine technical blockers prevent further meaningful work. Never invent observations, tests, historical records or completion percentages.

### Verified checkpoint — 2026-12-15 (v4.7.28)

- v4.7.28 merged via [PR #613](https://github.com/KSPOG/ksppluginsrelease/pull/613), squash merge `563bc43c4c49e1be1bda6f2d995713af3d3d2c76`. PR head `5b9d8a364b280d07802593625ca835e134ae7b04` was the exact local checkout validated with exit code 0; pinned Microbot 2.6.74 and Source Loader 2.3.3 JARs were SHA-256 verified before validation. Java 11 validation passed, including ValidationIsolationProbe, ActivityLogTest, the regression suites and DebugProbe. GitHub reported no PR workflow runs or status checks; this was local validation, not a CI pass.
- M14 partial: bounded 100-event process-local activity feed, five-second repeat aggregation, severity/category/item context, control-character cleanup and token/password/authorization/secret redaction; latest eight events appear in the collapsible Recent Activity sidebar section. Activity history is not persisted across client restarts. Persistent history, filtering/export, broader structured operational event coverage and live visual qualification remain outstanding. No additional full milestone completed.
- The validated build preserved the existing 37 configuration keys and defaults; no configuration migration was introduced.

### Recovery checkpoint — 2026-12-16 (v4.7.49)

- PRs #627–#635 advanced global collection batching, partial receipt reconciliation, historical receipt isolation and persistent missing-stock quarantine. Latest confirmed merge: PR #635, `0d5189e1266d04f1e986e2900aa9a37ad16a3e41`.
- M02/M03/M04/M05/M08 remain incomplete; v4.7.49 quarantine targets qualifying fully paid terminal purchases, not all receipt types. User logs confirm Source Loader compilation of 218 production sources and live Eternal boots recovery; full Java 11 regression execution and overall live qualification remain unverified. A new critical partial-batch deadlock is documented in M02. Do not mark new checklist items complete solely because a patch was merged.
- Prioritize M02/M03 receipt correctness and independent progress, with M16 validation in the same implementation PRs. Existing M00–M18 numbering and acceptance criteria remain authoritative; no separate proposed version-based milestone sequence is required.
