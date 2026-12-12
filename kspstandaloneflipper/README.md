# KSP Standalone GE Flipper 2.0.7

Start near a GE clerk with inventory coins and two empty inventory spaces. Scan mode is the default.
Enable **Execute offers** for one managed order at a time. Avoid changing offers, coins or stock while
it runs. Disable other trading plugins. Never run multiple instances on the same account.

The scanner downloads OSRS Wiki mapping, latest prices, 5m and 1h data. It estimates
net margin after a conservative 2% fee capped at 5 million GP per item.
Exemptions can make this estimate pessimistic. The optional deviation limit compares latest prices with
5m averages and 5m with hourly averages. Missing averages fail that filter when enabled.
100 basis points means 1% ROI. GP reserve is excluded before applying the budget and item cap.
Bank funding is optional.

## Capital and item performance

The scanner subtracts observed purchases from the Wiki item limit. Each additional fill
counts for four hours from observation, including partial buys that were later cancelled.
Repeated snapshots and sales never consume the limit twice. Restarting replays the
account journal. This is a conservative local estimate. Manual purchases, purchases by
other plugins and limits shared across different item IDs are outside its scope.

The plugin applies the reserve, budget and item cap before allocating capital.
It allocates 75% for new or mixed results, 50% after a loss or while cumulative net is
negative, and 100% after at least three completed trades with positive net and a majority
of wins, provided the last trade was not a loss. Two consecutive losses exclude that
item from new buys for one hour after its latest loss. Existing offers still reconcile.
The performance multiplier for estimated GP/hour is 1 + 0.25 × (wins − losses) / (flips + 2).
It changes ranking only.

Open history and select **Item performance** for sortable account totals by item,
including units sold, wins, losses, net GP, ROI on total cost, allocation and exclusion
end time in UTC. Only completed trades count. **Capital growth** shows cumulative realized
net and its percentage of opening trading capital (inventory GP after reserve, capped by
budget) from the first completed trade with a recorded baseline. Earlier results still
inform ranking and lifetime statistics. Bank transfers and unrealized stock do not add profit.

## Pricing and estimated GP/hour

The scanner compares the mean of the latest and five-minute midpoints with the hourly midpoint.
A move of at least 1% sets the rising or falling trend. Without five-minute averages it uses
the latest midpoint alone. Without both hourly prices it marks the trend unknown.
**Block price drops (%)** defaults to 10. Either price side can block a new buy when it falls
that far from the hourly average to the five-minute average or latest price, or from the
five-minute average to the latest price. Only available price pairs can be checked.
The guard does not cancel existing offers or liquidate stock.

**Pricing strategy** sets how much of the after-tax spread above 1 GP to spend on faster fills.
On a flat market Conservative keeps the quoted prices, Balanced (default) moves each side
inward by 10% of that room, and Aggressive uses 20%. Rising prices favor a higher bid.
Falling prices keep the bid at the low and lower the exit target. The adjusted prices drive
quantity, ROI, minimum profit checks and submission. A replacement still requires opt-in
and must satisfy the transaction loss limit.

For each side the scanner uses the lower of hourly volume and 12 times five-minute volume.
An unavailable side falls back to hourly volume. An explicit zero blocks entry. The slower
side limits quantity. Estimated cycle time in hours is 1/60 plus 20 times quantity divided
by each side's hourly flow, summed across both legs. This assumes one minute of overhead
and 5% participation per side. The scanner divides estimated batch profit, discounted for
price instability and weak historical margins, by that time. The overlay estimate is a
ranking heuristic. Only confirmed settlements enter realized GP/hour.

## Session controls

All automatic actions are off by default. They also require Execute offers.
Use a single account and start close to a banker and GE clerk. Timing settings are clamped to 1–1,440 minutes.

* **Fund from bank** checks the balance once per start when no order needs recovery.
  Target GP is the smaller positive investment cap plus the reserve. The plugin withdraws
  the shortfall up to the available bank GP. It never deposits your inventory or sells bank stock.
  Before withdrawal the journal stores both balances and the amount. On restart a pending
  transfer requires a live bank snapshot. If funding is disabled, open the bank manually.
  Matching deltas confirm receipt even after restart. Unchanged balances after 12 seconds
  skip funding for this session. Conflicting balances block execution for review.
* **Cancel stale offers** requests one abort after 15 minutes without progress by default.
  The plugin checks slot, item, side, quantity, price, fill, value and available widget action.
  A missing action leaves the order untouched. An unconfirmed abort moves to review after 15 seconds.
  A zero-fill cancelled buy gets a cooldown equal to the stale interval.
* **Reprice stale sales** also requires **Cancel stale offers**. Only automatically aborted
  sales with verified GP and returned stock qualify. The default allows two replacements
  per trade (range 0–10). Each uses the lower of the fresh high and the prior price minus
  one GP, raised if needed to respect **Maximum loss per trade (GP)**. The default is zero.
  The limit uses confirmed proceeds plus projected remaining proceeds after estimated tax,
  less actual purchase cost. If no lower price fits, the trade stops for review.
  The limit applies at submission and cannot guarantee the realized result.
* **Smart logout** waits five minutes online by default. It closes the GE and checks the
  pending order again before logging out. A changed fill restarts the timer. Stale handling
  takes priority. The default offline wait is five minutes. A confirmed logout permits one
  return attempt through Microbot on the original profile and world. Profile changes, pause,
  shutdown or disabling execution while offline cancel the return. Restarting while offline
  requires manual login. Handle authentication prompts manually.

## Recovery and accounting

The account-name journal lives under ~/.runelite/ksp/standalone-flipper. Each change writes a cumulative
snapshot with a checksum, an atomic replacement and a previous-file backup. An observed order must
match slot, side, item, price, quantity and monotonic fills. The game exposes no unique order ID, so
a manually recreated identical order cannot be distinguished. After restart, a recorded successful dispatch still requires an exact matching offer.
The plugin never automatically repeats an interrupted submission. Unconfirmed intents, missing
offers, conflicting stock and unresolved old snapshots require manual review. A recorded collection
can settle after restart if the slot cleared and inventory agrees. Partial buy cancellation can sell
only the confirmed stock. A replacement starts with zero fills and only the remaining stock. The
journal carries prior sale totals forward. Manual cancellations with returned stock require review.

For manual review, disable execution and stop the plugin. Check the GE, inventory and bank. Preserve
the account file and .bak before any repair. A backup can be restored by copying it over the primary
while stopped after checking it against current offers. Never discard an unresolved order to resume.
Old observations cannot establish a full cost basis and stay in the journal outside the results table.

Toggle **Open history and CSV export** to open the sortable table. Type a filter and press Enter.
Export writes visible rows to a new file. Time windows are rolling 24 hours and 7 days.
The sale field is the API value. Received GP is the inventory increase during collection.
Tax is blank if the field and received amount coincide. No second estimated fee is deducted.
Net and ROI include only fully settled requested quantities, including completed replacements. Simultaneous external coin changes
can invalidate this measurement. GP/hour uses plugin uptime. Projected stock profit uses the target price.

## Validation and parity

Compile from this directory with a JDK and both supplied JARs outside the repo.

```sh
cp="../../microbot-2.6.74.jar:../../KSP_Source_Loader-v2.3.3.jar"
out=$(mktemp -d)
javac --release 11 -proc:none -cp "$cp" -d "$out" *.java tests/*.java
for t in tests/*Test.java; do
  java -ea -cp "$out:$cp" net.runelite.client.plugins.microbot.kspstandaloneflipper.$(basename "$t" .java)
done
```

Local validation used ECJ -11 on Java 21 against Microbot 2.6.74 and Source Loader 2.3.3.
The ten assertion suites cover API linkage and Java 11 class files, journal recovery, accounting,
market filters, simulated API failures and session decisions. Live GE widgets, bank timing,
profile return and hot unload require in-client validation. Version 2.0.7 is a development build
on dev pending that validation. No stable binary has been published.

### Parity with geflipper

| Area | Standalone behavior |
|---|---|
| Recommendations | Independent Wiki scanner and ranking. External service, overlay reading and account integration excluded. |
| Offers | One verified slot, individual collection and optional stale abort. Optional replacement of verified returned stock. |
| Banking | Optional capped GP withdrawal, noted stock normalization and inventory guards. No bulk deposit or unrelated liquidation. |
| Statistics | Persistent account ledger, period results, CSV and per-trade review. Ambiguous settlements excluded. |
| Session | Optional same-profile return after an unchanged offer. Manual login after interrupted sessions. |
| Diagnostics | Overlay, transition logs, settlement evidence, bank receipts and market errors. |

## Changelog and Discord release notes

**KSP Standalone GE Flipper 2.0.6–2.0.7**
- Track remaining buy limits across restarts and size orders from settled item results.
- Show capital growth and sortable item statistics. Temporarily exclude repeated losses.
- Retain all 27 existing configuration keys.

**KSP Standalone GE Flipper 2.0.4–2.0.5**
- Rank by estimated GP/hour using two-sided liquidity, market history and settled results.
- Add trend-aware pricing and price-drop protection. Preserve all 25 previous keys.

**KSP Standalone GE Flipper 2.0.2–2.0.3**
- Recover dispatched orders and bank withdrawals from the account journal.
- Reconcile partial sale proceeds across restarts without counting prior fills twice.
- Keep all 22 previous settings and add repriceStale, maxReprices and maxLossGp.

**KSP Standalone GE Flipper 2.0.1**
- Retry a delayed or invalid hourly response using the previous completed UTC hour. Reuse validated hourly data only while fresh. Logs include the endpoint, received and expected Unix timestamps and age in seconds.
- A failed 5m refresh shows Ready - 1h only. The volatility filter still requires both averages when enabled. No volume is fabricated. The 180-second snapshot limit and per-side price age checks still apply.
- If the quote or client changes before a buy is sent, archive the unsent intent and rescan. Uncertain submissions still need review.

**KSP Standalone GE Flipper 2.0.0 • dev**
- Optional GP funding, stale-offer cancellation and smart waiting. All default off.
- Session countdown, free inventory space, tradeable stacks and offer age on the overlay.
- Existing 16 configuration keys retained. Minimum client now matches Microbot 2.6.74.
- Test in scan mode first. Live client verification pending.

The combined update includes 1.1.1 banking, 1.1.2 offer lifecycle, 1.1.3 settings,
1.1.4 overlay, 1.1.5 logs, 1.1.6 API checks, 1.1.7 regression coverage,
1.2.0 parity review and 2.0.0 release preparation.

**KSP Standalone GE Flipper 1.0.8 • development build**
- Combined 1.0.6–1.0.8 recovery, settlement and sortable history with CSV export.
- Fixed collection destination. Added market deviation, ROI, reserve, item cap and statistics controls.
- Keep scan mode enabled while checking your setup. Live validation is pending.

1.0.5 added intent logging, backups and observation IDs. 1.0.4 added account snapshots.
1.0.3 isolated unrelated slots. 1.0.1 added diagnostics. Initial release introduced standalone scanning.

**1.1.0 • market ranking and review controls**

The 1.0.9–1.1.0 update ranks expected batch profit using five-minute and hourly after-fee
margins, price deviation and prior completed net GP per unit. The weights are heuristics.
The overlay shows the reference margins and prior results. A question mark means missing evidence.
The ranking score never enters reported profit. Unchanged offers get a warning after 15 minutes.

To archive a current REVIEW trade after independently resolving it, switch to scan mode, open
the bank, select the history row and use **Archive reviewed trade**. The account must have no
matching GE offers or matching stock in the bank or inventory. This preserves the record and
excludes it from profit. Legacy snapshots still require separate manual review.
