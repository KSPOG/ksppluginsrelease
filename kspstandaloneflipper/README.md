# KSP Standalone GE Flipper 1.1.0

Start near a GE clerk with inventory coins and two empty inventory spaces. Scan mode is the default.
Enable **Execute offers** for one managed order at a time. Avoid changing offers, coins or stock while
it runs. Disable other trading plugins. Never run multiple instances on the same account.

The scanner downloads OSRS Wiki mapping, latest prices, 5m and 1h data. It ranks the estimated total
margin at the latest low and high, after a conservative 2% fee capped at 5 million GP per item.
Exemptions can make this estimate pessimistic. The optional deviation limit compares latest prices with
5m averages and 5m with hourly averages. Missing averages fail that filter when enabled.
100 basis points means 1% ROI. GP reserve is excluded before applying the budget and item cap.
A purchase starts a conservative four-hour item cooldown. Open-bank coins are informational only.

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

Local validation used ECJ -11 on Java 21 with the real JARs. Live trading, client restart and loader
hot unload still need an in-client test. The loader hook closes the market worker and history window.
The existing geflipper follows external suggestions and tracks session fills. This plugin uses independent
quotes, persistent history, single-slot collection and its own overlay. External suggestion reading,
bulk deposit and account login are excluded. Smart logout, automatic stale-order management, longer
historical trend scoring, automatic bank withdrawals and a guided review workflow remain absent.

## Changelog and Discord release notes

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
