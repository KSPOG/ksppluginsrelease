# KSP F2P Gathering Profit 0.0.48

## First run

Load the dev source through KSP Source Loader 2.3.3 on Microbot 2.6.74. Verify that the overlay shows 0.0.48. Start on an F2P world near a bank. For a first production test, select a single skill and a [recipe](RECIPES.md) for which you own the tools and ingredients. Turn off GE automation if you want to test without trades. Watch the bank and inventory counts after the first batch.

## Configuration and objectives

Existing profiles retain their group, keys, enum names and defaults. No reset or file conversion is needed. The only new key since PR 496 is `sessionTrends`, off by default.

| Goal | Settings |
|---|---|
| Earn GP | Profit only ranks by projected GP/h. Capital growth discounts production with expensive inventory requirements. |
| Train with profitable methods | Experience only ranks by XP/h. Leave projected losses off. |
| Balance XP and GP | Combined gives equal weight after scaling 100,000 GP/h and 50,000 XP/h to one point each. The two priority modes use 75/25 weighting. Balanced and Custom use saved weights. |
| Reach specific levels | Set real level targets and select AUTO with Skill goals only. Set a target to zero to disable it. |
| Keep a cash buffer | Set fixed and percentage reserves. The larger one applies. Enable coin goal protection to include the target in that floor. Reinvestment and maximum spending further limit purchases. |
| Avoid purchases | Enable stock-only processing and disable automatic buying. Check automatic selling separately. |
| Compare performance | Enable Save GE history and Record and show session trends. Show finance displays comparisons. Show details expands pace and cost information. |

## Financial records

A projected margin is a price-based estimate. A recorded receipt is observed coin growth after collection. Matched profit subtracts the tracked cost of sold items. Unknown starting stock can leave a sale unmatched. Interrupted activity, simultaneous deposits or external trades can leave gaps. The difference between reported consideration and observed receipts cannot independently prove an exact tax amount. Read the [accounting and recovery notes](README.md#local-ge-collection-history) before relying on the totals.

## Troubleshooting

| Symptom | Action |
|---|---|
| Resolve GE slot | Open the GE and manually inspect the numbered slot. Resolve the trade and keep the empty slot visible for five seconds. The controller then checks the bank. |
| Receipt mismatch | Stop trading. Check actual coins, pending collections and concurrent activity before restarting. |
| No eligible goal | Check real levels, selected skill, stock, reserves, price availability and minimum restock size. |
| No market history | Allow time for the request queue. Missing or stale history prevents screened projections. |
| Production stalled | Check location, tools, unnoted inputs, inventory space and the production interface. Record the recipe and visible widget before retrying. |
| History paused | Stop duplicate clients and back up the account files before investigating permissions or damaged rows. |

## Developer checks and limits

Run [the loader regression command](README.md#development-and-validation) after changing sources. Keep the 91 saved recipe names aligned with the catalog and configuration enum. Selection caches last one comparison only. GE recovery records an outstanding slot before dispatch and does not claim ownership across restarts. Session summaries use an independent bounded file.

Live checks remain for delayed GE updates, partial fills, interrupted orders, noted withdrawals, interrupted batches and station widgets. Inspect the first bank snapshot and subsequent deltas. Early salmon and redberry pie require a fixed recipe, owned inputs only and early cooking enabled. Their projections use estimates. An interrupted trade cannot be reconstructed from a slot number. The local buy-limit window cannot see purchases by other clients.

See the [dev changelog](CHANGELOG.md) for release notes.

## Testing tanning

Choose Crafting and explicitly select TAN_LEATHER or TAN_HARD_LEATHER. Start at Al Kharid bank with cowhides and spendable coins. With 27 hides, expect 27 GP spent for leather or 81 GP for hard leather. Confirm the Trade and Tan All actions, the 27 matching outputs and the next bank deposit. A fee mismatch pauses the controller. Check whether coins or inventory changed independently before restarting.

## Recovery checks for 0.0.48

After a bank request the plugin waits up to 12 seconds for the expected inventory count and the opposite quantity change in the corresponding bank stack on a newer update. A partial change keeps the request pending. Overshoots, reversed changes or timeouts pause the action. If paused, inspect the bank, inventory and any GE order before restarting. A tanning batch needs matching changes to hides, leather and GP. A late or uncertain collection does not trigger a second click.

For live verification, test a full inventory of hides without coins, a partly funded batch and a delayed Tan All result. Test an interrupted partial sale with an unrelated offer in another slot. Check that the other offer stays untouched and that the original unsold quantity returns before repricing.

The [OSRS Wiki burn table](https://oldschool.runescape.wiki/w/Cooking/Burn_level) confirms normal no-burn thresholds of 58 for salmon and 45 for redberry pie. Lower-level estimates are still restricted to fixed recipes with owned inputs and early cooking enabled.

For an early cooking test, compare the sample count with completed batches at the same level. After 20 attempts check the estimate against (successes + 1) / (attempts + 2). For a multi-input restock with saved history, stop after the first verified buy and check its cost and remaining limit after restarting. Resolve any pending GE slot before continuing.

For a split update, check that the next withdrawal waits for the correct bank stack even if another stack changed first. A full GE sale must reduce total stock by the exact filled quantity before receipts are recorded. Reusing the interrupted slot or losing observations for over 2.5 seconds during the bank check requires a fresh five-second empty-slot check.

Check a five-bar smithing recipe and an early salmon or redberry batch. The controller waits for final counts before banking. A persistent mismatch pauses production for review. During the same session, switching foods preserves each food’s samples separately at each level.

Test a cancelled buy with no fills and a partially filled buy. Before repricing, the combined inventory and bank balance should equal the pre-order balance less the executed cost. Stop between verified purchases and check that the completed slot is clear on restart. The marker for an unresolved offer still requires manual review.

For steel, verify one iron ore and two coal per attempt. A late coal update should delay banking. Production deposits one item type at a time so each bank change can be checked independently. The [ordinary range table](https://oldschool.runescape.wiki/w/Cooking/Burn_level) supplies all 16 no-burn boundaries. The projection caps earlier interpolated results at 255/256. This cap is a planning assumption.

With Save GE history enabled, stop after several confirmed outputs in a longer steel batch. On restart check that only the last reconciled portion entered the ledger, then reopen history to verify that the totals remain unchanged. Back up the CSV and its pending file together before investigating a recovery error. Check that the bank stack never moves beyond the requested quantity. A fresh update in the wrong direction pauses the transfer for review.
