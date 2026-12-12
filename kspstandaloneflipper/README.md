# KSP Standalone GE Flipper v1.0.0

Independent plugin. Does not read or require Flipping CoPilot, its overlays, login, or service.

Uses the OSRS Wiki mapping, latest and 1h endpoints. Ranks candidates by estimated batch net margin, filters stale quotes, membership, buy limit, liquidity, exclusions and available inventory coins. Buy at latest low, sell at latest high; prices and fills are not guaranteed. Estimated tax is 2% capped at 5 million per item, conservatively applied to all candidates. One active GE slot maximum.

Start near a GE clerk with coins, no existing offers, and no existing inventory of the recommended candidate. Scan-only is the default; explicitly enable Execute offers to submit. Do not run both flippers together. Existing offers are not automatically adopted. Uncertain submission/collection stops new orders rather than duplicating them. Pending offers require manual cancellation if stale; no automatic loss-taking, bank recovery, persistent ledger or smart logout in this initial version. Four-hour in-session cooldown after a completed flip is conservative, not a persistent GE limit tracker. Restart recovery requires manual review of outstanding offers and inventory.

Compilation and client integration have not been verified. This is an initial implementation, not a claim of parity with the Copilot follower.
