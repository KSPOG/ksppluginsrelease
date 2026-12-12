# KSP Standalone GE Flipper v1.0.5

Independent plugin. Does not read or require Flipping CoPilot, its overlays, login, or service.

Uses the OSRS Wiki mapping, latest and 1h endpoints. Ranks candidates by estimated batch net margin, filters stale quotes, membership, buy limit, liquidity, exclusions and available inventory coins. Buy at latest low, sell at latest high; prices and fills are not guaranteed. Estimated tax is 2% capped at 5 million per item, conservatively applied to all candidates. One active GE slot maximum.

Start near a GE clerk with coins, at least one free GE slot, and no existing inventory of the recommended candidate. Scan-only is the default; explicitly enable Execute offers to submit. Do not run both flippers together. Unrelated existing offers are ignored and never collected automatically. The plugin tracks one matching offer at a time; existing offers are not adopted after restart. Uncertain submission/collection stops new orders rather than duplicating them. Pending offers require manual cancellation if stale; no automatic loss-taking, bank recovery, persistent ledger or smart logout in this initial version. Four-hour in-session cooldown after a completed flip is conservative, not a persistent GE limit tracker. Restart recovery requires manual review of outstanding offers and inventory.

Compilation and client integration have not been verified. This is an initial implementation, not a claim of parity with the Copilot follower.

## v1.0.1 diagnostics

The overlay uses a 275px preferred width, separate activity/market/recommendation sections, wrapped status text and formatted GP. Search logs for `Standalone Flipper`: startup settings, login/global pause/action gate, market endpoint HTTP response and duration, candidate rejection counts, and GE action dispatch. Status and scan heartbeats are limited to 30 seconds; changes in status are logged immediately. Scan-only mode no longer depends on the native action gate, but still honors the global pause. This release does not change order pricing or recovery strategy.

## v1.0.3

Unrelated occupied slots no longer block a new flip when a usable slot is free. Candidate selection excludes items already offered. Collection targets the matched slot only. The overlay displays occupied/free and owned slots, and logs individual offer states. Persistent recovery remains outstanding.

## v1.0.4 transaction audit

The account-scoped local journal atomically saves the most recent matched offer snapshot, including slot, state, quantity, filled quantity, price and reported transaction value. On startup the prior record is loaded for review; it is not proof of ownership and does not authorize actions. Overlay shows audit status and last observed completed buy and sale values separately, not realized profit. Automatic recovery, a complete historical ledger and net profit accounting are not included.

## v1.0.5 — persistent observation ledger (partial M1/M2)

The journal now preserves consecutive distinct observations and pre-dispatch intents
with a schema version, record IDs, timestamps, transaction IDs and an atomic backup.
Legacy snapshots are retained as review-only records. Malformed or unresolved
journals block automatic execution rather than permitting new offers. Backups are
retained for manual recovery; they are not automatically trusted. A completed
observed sale permits another session, but is not proof of realized net profit.
Inventory must match a terminal observed purchase before sale dispatch.

Compiled with Eclipse Java compiler targeting Java 11 against the supplied
Microbot 2.6.74 and Source Loader 2.3.3 JARs. The standalone journal test covers
account separation, duplicate observations, backup creation and corruption detection.
Runtime hot reload, automatic recovery, actual tax and profit accounting and history
UI remain unverified or unimplemented. This is not a stable release.
