# KSP Smart Superheat

A Microbot plugin that checks the bank before selecting a Superheat Item route, consumes complete input batches you already own, liquidates supported bar stock before committing fresh cash, and auto-restocks profitable recipes through the Grand Exchange.

## v0.2.7 — selectable market prices

Choose CoPilot + Wiki fallback (default), CoPilot only, or OSRS Wiki only. Missing quotes from a strict source do not trigger trades using another provider. Restart after changing source.

## v0.2.6 — non-blocking market scans

Smart Superheat no longer downloads the Wiki snapshot directly in its processing
loop. It uses the shared CoPilot-first, Wiki-fallback worker and reports usable
versus missing market routes, source, and the missing price. Cold or incomplete
data is retried in three seconds; complete but below-gate markets use the
configured refresh interval. Saved settings and profit gates are unchanged.

## v0.2.5 — passive offers, recommended settings and waiting-state diagnostics

New or missing settings are explicitly populated before the script starts. The complete
all-minimum/unchecked settings profile (including 1% spend, 10-second GE timeout,
and disabled auto-sell) is repaired once per saved configuration when detected.
Individually customised settings and previously configured fixed bars are preserved.
Local Mule and Break Handler remain disabled by default; their minimum-value
profiles are restored only as part of the detected repair, without touching
active or customised mule/break settings.

| Setting | Recommended default |
| --- | ---: |
| Bar selection | Automatic (best available) |
| Minimum profit per bar | 10 GP |
| Minimum ROI | 1% |
| Minimum projected GP/h | 0 (disabled) |
| GE buy markup / sale discount | 0% / 0% |
| Cash reserve | 10,000 GP |
| Max spend | 85% of spendable cash |
| Price refresh | 60 seconds |
| GE offer timeout | 60 seconds |
| Bank overhead estimate | 5 seconds |
| Cast delay minimum / maximum | 150 / 300 ms |
| Auto-sell output | Enabled |
| Bank whole inventory | Enabled |
| Local Mule / Break Handler | Disabled |

The waiting overlay now shows the best evaluated valid quote, even when it fails
the profit gate, including estimated profit, ROI and GP/hour. The spendable cash
figure is refreshed during every successful bank scan instead of only during restocking.
The scan log reports valid/unavailable quote counts, the best candidate, actual
coins, reserve-derived spendable cash and the configured spending/profit limits.
A valid below-gate preview is diagnostic only; it is never used to place an offer.
If data is missing from some eligible recipes, the log reports that separately.

A recognised equipped fire staff removes the four Fire runes per Superheat cast.
Equip an owned fire staff manually before starting to reduce estimated input cost.
The plugin still waits rather than automatically buying below the configured gates
in Automatic mode. These settings cannot guarantee a profitable live recipe.

## Supported recipes

- Bronze bar
- Iron bar
- Silver bar
- Lead bar (members)
- Steel bar
- Gold bar
- Mithril bar
- Adamantite bar
- Cupronickel bar (members)
- Runite bar

The plugin filters recipes by your real Smithing level and requires 43 Magic.
Members-only recipes are considered only when the account has membership and is currently on a members world.

## Bar selection (v0.2.2)

Select **Bar selection** in the RuneLite plugin configuration:

- **Automatic (best available)** (default): retain existing bank-aware, profit-ranked recipe selection.
- **Bronze, Iron, Silver, Lead, Steel, Gold, Mithril, Adamantite, Cupronickel, or Runite bar**: only use the selected recipe for casting and GE ingredient purchases.

Fixed mode honors real Smithing level, members-world requirements, valid market price data, the cash reserve, and the maximum spend percentage. **A manually selected bar bypasses the Auto-only minimum profit, ROI, and projected GP/hour thresholds for fresh restocking.** This may intentionally buy inputs for an unprofitable recipe; only use fixed mode if you accept that risk. Complete input batches already held in the bank can still be used before any new purchases. When Auto-sell output is enabled, fixed mode sells only the selected bar; unrelated banked bar stock is left untouched.

Version 0.2.2 fixes a case where fixed mode was blocked from purchasing any ingredients because the selected bar did not meet the Auto profit gates. Check logs for `Smart Superheat recipe selection`, `restock approved`, and `restock blocked by cash budget` when diagnosing purchases. A fixed selection does not override insufficient coins or unavailable market quotes.

Selecting a bar means one **bar type**, not stopping after producing one individual bar. The plugin continues processing batches of that type while resources and the configured buying rules permit.

## Grand Exchange movement and banking (v0.2.0)

When started **outside the Grand Exchange**, Smart Superheat walks to Microbot's canonical
`BankLocation.GRAND_EXCHANGE` destination (the same destination used by
`Rs2GrandExchange.walkToGrandExchange()`). The plugin cancels its approach route once
the player reaches the GE. It does not choose any alternative bank destination.

While **inside the GE**, all banking uses a live RuneLite `Banker` NPC with
a verified `Bank` action; all trading uses a nearby `Grand Exchange Clerk`
with a verified `Exchange` action. Both actors must be inside the GE and
within the configured local-interaction distance. Smart Superheat never scans
`Bank booth` objects or invokes `KspVerifiedBank.openBank()`, which may
select the Cooking Guild booth. Direct actor menu actions avoid Microbot's
automatic cannot-reach recovery. If no suitable actor is visible, it retries
in place rather than walking to a distant booth.

Bank-open confirmation uses RuneLite's `BANKMAIN` interface, as recognized
by Microbot's `Rs2Bank.isOpen()`.

### Confirm the updated plugin is loaded

The startup log must show **`KSP Smart Superheat v0.2.7 started`**. A log
showing `v0.1.8` means the old compiled/plugin-loader version is still running:
the new GE-only fixes cannot affect that process. Update the installed Smart
Superheat source/JAR from the `dev` branch, reload/recompile the plugin using
the source loader or replace the old JAR, and restart the client if necessary.
Avoid keeping two loaded copies of Smart Superheat.

## Bank-aware route selection

Smart Superheat opens the bank before its initial market decision so the route selector has a current view of existing ores, runes and bars.

Complete Superheat batches that are already owned are used before the plugin commits cash to a new restock. This avoids the old startup behavior where the plugin could immediately report `No profitable recipe` without first considering usable bank stock.

The configured profitability gates apply to **new input purchases**. If the bank already contains a complete batch, the plugin may consume that stock even when the current replacement-cost quote has moved below the purchase gate. Once the existing inputs are exhausted, the normal profitability checks are applied again before another GE buy is allowed.

## Profit model

The scanner prefers the public Flipping Copilot stream with OSRS Wiki latest-price fallback. Passive input and output values estimate offered rather than guaranteed fill prices. It includes the
tradeable Sailing-era Lead and Cupronickel Superheat recipes as well as the classic bars.

For every bar it estimates:

`output passive sell offer - GE tax - ore costs - Nature rune - Fire runes`

If a recognised fire-providing staff is equipped, Fire rune cost is treated as zero.

The configured GE buy markup and sell discount are included before a recipe is approved for a **new restock**. New purchases must satisfy:

- Minimum GP profit per bar
- Minimum ROI
- Optional minimum projected GP/hour

Projected GP/hour is used to rank routes. It accounts for the different ore/coal inventory ratios and the configured banking-overhead estimate.

## Smart restocking

- Banked complete input batches are consumed before new inputs are purchased.
- Existing banked ores/runes are included when calculating how many complete bars can already be processed.
- `Cash reserve` is never intentionally allocated to a new restock plan.
- `Max spend %` limits how much spendable cash one restock may commit.
- Before any new input purchase, the selected recipe must still satisfy the configured profit, ROI and projected-GP/hour gates.
- If supported output bars already exist, `Auto-sell output` liquidates them before a new input restock is started.
- Saleable output includes both bars made during the current session and supported bars that were already in the bank when the plugin started.
- Existing output can still be liquidated when no recipe currently qualifies for a new profitable restock.
- All available Nature runes are treated as part of the usable supply pool.
- Restocking uses only free GE slots.
- The plugin does **not** intentionally cancel unrelated GE offers.
- Buy/sell offers are repriced by the existing GE retry logic instead of blindly placing unrelated replacement offers.

## Output liquidation

When `Auto-sell output` is enabled, supported bar stock is treated as working capital rather than protected historical stock.

Before buying another input batch the plugin scans the bank for supported outputs. It sells the selected recipe's bars first when present, then continues through other supported bar types until there is no saleable output stock left. The bank quantity observed at sale time is authoritative, so pre-existing bars are intentionally included.

Bars are withdrawn with the bank in **note mode** and verified in the inventory before the Grand Exchange sale is placed.

Output liquidation uses the bar's live sell price directly. It does not require a complete ore/rune recipe quote merely to sell bars that are already owned.

Disable `Auto-sell output` if you do not want existing supported bars liquidated automatically.

## Grand Exchange entry and pricing

Input buy prices use the configured markup over the current market low. Output sell prices use the configured discount from the current market high. The existing timeout/reprice flow can adjust an active offer when it does not fill at the initial price.

Only free GE slots are used for new input buys. Existing unrelated offers are left alone.

## Overlay

The overlay shows:

- State and current action
- Selected recipe
- Fire-rune source/cost mode
- Profit per bar
- ROI
- Projected GP/hour
- Input cost, output price and GE tax
- Batch capacity
- Bars made / bars per hour
- Estimated session profit / profit per hour
- Saleable output stock
- Craftable bank stock
- Spendable cash
- Magic XP and Smithing XP
- Runtime

## Important behavior

`Bank whole inventory` is enabled by default so the plugin has a predictable processing inventory. The persistent Nature-rune stack is exempt from that banking cleanup.

Disable `Bank whole inventory` if you want unrelated inventory items left untouched. Doing so may reduce or prevent valid Superheat batches when too few inventory slots remain.

A falling market margin does not force the plugin to abandon a complete input batch that is already owned. It does prevent the plugin from purchasing another batch once the existing stock is exhausted.

If live market data needed for route selection is unavailable, the status reports the missing item, the number of usable routes, and whether priced routes fail the profit gate. Smart Superheat v0.2.6 uses the shared non-blocking CoPilot market lookup with timestamp-validated Wiki fallback. No HTTP request runs in the recipe scan itself. Missing or partial quotes are retried every three seconds until prices arrive; a fully priced market below the configured gate uses the normal refresh interval. Existing output stays untouched while its sell price is unavailable.

## Install in Microbot-Hub

Copy the Java files into:

`src/main/java/net/runelite/client/plugins/microbot/kspsmartsuperheat/`

Then build your plugin/client using your normal Microbot-Hub Gradle workflow.

For a single-plugin build in setups that support `-PpluginList`, use the plugin class name configured by your hub/build scripts.

## Notes

Market profit is an estimate, not a guarantee. Prices can move between the Wiki quote, the GE offer, and the eventual fill. The markup/discount controls are there to give the new-purchase profit filter a safety buffer.
