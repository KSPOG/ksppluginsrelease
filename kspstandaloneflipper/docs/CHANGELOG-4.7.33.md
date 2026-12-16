# v4.7.33 Transaction Reconciliation Release Notes

Target: Microbot 2.6.74 / KSP Source Loader 2.3.3 / Java 11.

## Failure analysis
The 42 Sapphire necklaces purchased for 15,540 GP were recovered repeatedly from cancelled SELL offers and relisted. A subsequent cancelled collection timed out, leaving REVIEW with the cancelled sale terminal and stock returned. The generic REVIEW inspector used the missing-purchase refund proof path and reported "No shared debit checkpoint". That debit checkpoint is not the appropriate evidence for a sale returning stock.

## Reconciliation changes
- A cancelled sale with verified purchased quantity and terminal evidence is distinguished from a missing purchase; existing purchase orphan verification is unchanged.
- Stock-only cancelled sale receipts can use their recorded collection GP checkpoint if the exact returned stock, unchanged GP, account/world and unique ownership can be established over two observations. Pending competing receipts, changed stock, unknown GP, mismatched world or matching GE offers prevent automatic settlement.
- Partial sale fills continue to require a verified GP receipt before tax and proceeds are recorded. Original cost, purchased quantity and cumulative sold/proceeds are retained; no additional purchase is created on REVIEW-to-HELD recovery.
- Repricing exhaustion preserves HELD stock, without forcing a review merely because the retry limit was reached.
- The scheduler reports the specific item, slot, state, pending evidence and elapsed waiting duration instead of a generic offer-reconciliation message.
- Rate-limited diagnostics report pending REVIEW stock, quantities, original costs and proceeds; REVIEW-to-HELD reconciliation is logged.
- Existing Smart Logout, wiki/Copilot price feeds and loss-limit checks are not intentionally altered.

## Regression
Added `tests/CancelledSaleReconciliationTest.java`, covering delayed returned stock, stock/GP/world mismatches, competing receipts, duplicate settlement, partially filled sales, purchase-vs-sale classification and transaction-specific blocker text.

## Validation caveat
Full compilation and regression validation must include the actual pinned Microbot 2.6.74 and KSP Source Loader 2.3.3 JARs. The repository workflow reads `KSP_MICROBOT_URL` and `KSP_SOURCE_LOADER_URL`. Java 11 syntax-only parsing cannot establish full binary compatibility. Never merge this release unless the full validation requirement is met.
