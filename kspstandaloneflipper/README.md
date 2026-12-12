# KSP Standalone GE Flipper 2.0.1

Start near a GE clerk with inventory coins and two empty inventory spaces. Scan mode is the default.
Enable **Execute offers** for one managed order at a time. Avoid changing offers, coins or stock while
it runs. Disable other trading plugins. Never run multiple instances on the same account.

The scanner downloads OSRS Wiki mapping, latest prices, 5m and 1h data. It ranks the estimated total
margin at the latest low and high, after a conservative 2% fee capped at 5 million GP per item.
Exemptions can make this estimate pessimistic. The optional deviation limit compares latest prices with
5m averages and 5m with hourly averages. Missing averages fail that filter when enabled.
100 basis points means 1% ROI. GP reserve is excluded before applying the budget and item cap.
A purchase starts a conservative four-hour item cooldown. Bank funding is optional.

## Session controls

All three automatic actions are off by default. They also require Execute offers.
Use a single account and start close to a banker and GE clerk. Timing settings are clamped to 1–1,440 minutes.

* **Fund from bank** checks the balance once per start when no order needs recovery.
  Target GP is the smaller positive investment cap plus the reserve. The plugin withdraws
  the shortfall up to the available bank GP. It never deposits your inventory or sells bank stock.
  Both balances must reconcile within 12 seconds. Inspect an uncertain withdrawal before restarting.
* **Cancel stale offers** requests one abort after 15 minutes without progress by default.
  The plugin checks slot, item, side, quantity, price, fill, value and available widget action.
  A missing action leaves the order untouched. An unconfirmed abort moves to review after 15 seconds.
  A zero-fill cancelled buy gets a cooldown equal to the stale interval.
  Automatic repricing and loss-taking are excluded.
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
a manually recreated identical order cannot be distinguished. Interrupted unconfirmed intents, missing
offers, conflicting stock and unresolved old snapshots require manual review. A recorded collection
can settle after restart if the slot cleared and inventory agrees. Partial buy cancellation can sell
only the confirmed stock. Partial sales with returned stock stop for review.

For manual review, disable execution and stop the plugin. Check the GE, inventory and bank. Preserve
the account file and .bak before any repair. A backup can be restored by copying it over the primary
while stopped after checking it against current offers. Never discard an unresolved order to resume.
Old observations cannot establish a full cost basis and stay in the journal outside the results table.

Toggle **Open history and CSV export** to open the sortable table. Type a filter and press Enter.
Export writes visible rows to a new file. Time windows are rolling 24 hours and 7 days.
The sale field is the API value. Received GP is the inventory increase during collection.
Tax is blank if the field and received amount coincide. No second estimated fee is deducted.
Net and ROI include only completely settled, uncancelled trades. Simultaneous external coin changes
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
The seven assertion suites cover API linkage and Java 11 class files, journal recovery, accounting,
market filters, simulated API failures and session decisions. Live GE widgets, bank timing,
profile return and hot unload require in-client validation. Version 2.0.1 is a development build
on dev pending that validation. No stable binary has been published.

### Parity with geflipper

| Area | Standalone behavior |
|---|---|
| Recommendations | Independent Wiki scanner and ranking. External service, overlay reading and account integration excluded. |
| Offers | One verified slot, individual collection and optional stale abort. No bulk collection or price modification. |
| Banking | Optional capped GP withdrawal, noted stock normalization and inventory guards. No bulk deposit or unrelated liquidation. |
| Statistics | Persistent account ledger, period results, CSV and per-trade review. Ambiguous settlements excluded. |
| Session | Optional same-profile return after an unchanged offer. Manual login after interrupted sessions. |
| Diagnostics | Overlay, transition logs, settlement evidence, bank receipts and market errors. |

## Changelog and Discord release notes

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
