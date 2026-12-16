# KSP Standalone GE Flipper 4.7.41

## Global collection batch checkpoint recovery

- Permit verified pending multi-offer collection batches to expand when additional terminal GE offers appear, retaining the original receipt group identity.
- Tolerate intermediate, durably journaled batch-size changes during Source Loader interruption while rejecting mismatched receipt identity, world, baseline GP or timestamp.
- Rebuild interrupted membership checkpoints against live unchanged terminal offers. Never dispatch Collect until the recovered batch membership and size checkpoints agree.
- Add regression coverage for two-to-three offer expansion and intermediate checkpoint replay.
- Global collection continues to use only the overview Collect to inventory widget (30474246); it does not collect to bank or use individual slots.

**Validation:** Full Java 11 compile and regression execution require checksum-pinned Microbot 2.6.74 and KSP Source Loader 2.3.3 JARs. Do not treat source-only review as full validation.

# KSP Standalone GE Flipper 4.7.32

## Smart Logout reliability (v4.7.32)

- Evaluate all live, unchanged GE offers before departure, not just the selected scheduler slot. A stale offer that is *not* eligible for cancellation can still enter a bounded Smart Logout rest.
- Keep actionable stale cancellations, unsettled collections, bank transfers, reviews, offer intents, unsafe interfaces and login/account verification online for reconciliation. Never cancel or reprice a confirmed protected sale just to log out.
- Treat missing, incomplete and expired price quotes or unknown fill estimates as reasons for a short recheck, rather than permanently blocking a verified standing offer. Actual material price drops remain blocking or urgent.
- Preserve the verified GE interface closure, one-time logout request and confirmed login-screen transition before starting the offline timer. The return still uses the original profile and world.
- Both OSRS Wiki and Flipping Copilot providers remain unchanged.


## Public price provider

Choose **Trading & Market Filters → Price Source → Flipping Copilot** to select the public OSRS price stream used by the Live Prices website. No Copilot credentials, API key, account details, cookies, or separate plugin are required or sent.

- The public HTTP stream uses a slim snapshot request followed by length-delimited protobuf price updates.
- The selected source supplies latest buy/sell prices and original per-side timestamps. OSRS Wiki still supplies item mapping, buy limits, membership and historical price/volume buckets for the existing risk and liquidity model.
- The market engine never silently substitutes Wiki latest prices for missing or stale Copilot prices.
- Source switches invalidate published quotes; connection loss, rejected frames, missing volume evidence and stale snapshots fail closed.
- The worker maintains one selected stream, cancels it on source change or shutdown, reconnects with bounded backoff, respects Retry-After and stops retrying after HTTP 401/403 until the source is reselected.
- Market diagnostics expose connecting, connected, stale, reconnecting and access-denied states dynamically.

The request and wire schema are derived from the public site's JavaScript (index-DcnUpecc.js). Live server connectivity and third-party programmatic usage permissions remain to be verified. The website terms prohibit crawling/scraping; this adapter uses the public data endpoint rather than scraping HTML or bypassing authentication. Review the provider's [terms](https://flippingcopilot.com/legal-and-tos#tos) and obtain permission where required before distributing or enabling automated access.

# KSP Standalone GE Flipper 4.7.11

## Changes in 4.7.11

- Shared immutable presentation snapshots for the sidebar and overlay.
- Consistent runtime, GP, slot and recovery-hold formatting.
- Account-specific presentation invalidation during lifecycle transitions.
- Dashboard balance values captured before asynchronous Swing rendering.
- Added presentation immutability and unavailable-data regression coverage.

## Changes in 4.7.10

- Explicit win, loss, break-even and unclassified settlement counts.
- Correct mean and weighted ROI using eligible settlements only.
- Undefined ROI is displayed as unavailable.
- Dashboard win rate excludes unclassified settlements.
- Added Year UTC statistics and corrected table column formatting.
- Preserved historical GP aggregates and journal compatibility.
- Extended statistics integrity and UTC boundary regression coverage.

## Changes in 4.7.9

- Client-process session timing survives plugin reloads and resets when the client restarts.
- Completed transactions retain explicit settlement-session attribution.
- Historical journals, lifetime profit and membership statistics remain preserved.
- Dashboard separates current-session profit, lifetime realized profit and capital growth charts.
- Added regression coverage for session isolation, journal serialization and classloader replacement.
- Legacy transactions without session identifiers retain timestamp-based attribution.
- Live client restart and account-switch qualification remain outstanding.

## Changes in 4.7.8

- Centralize dashboard presentation authorization and invalidate advanced dashboard state whenever authorization fails.
- Preserve explicit dashboard dismissal during temporary client snapshot failures.
- Retain pending dashboard requests until verified account data becomes available.
- Extend deterministic sidebar lifecycle regression coverage for blocked authorization, missing journals, dismissal preservation and stale balance masking.
- Preserve all 37 configuration keys, existing settings and backward-compatible journals.

## Changes in 4.7.7

- Preserve verified dashboard presentation during successful same-account transaction snapshots.
- Explicitly invalidate presentation after unavailable client data, account mismatch, ambiguous funding receipts or worker exceptions.
- Suppress stale account-specific activity messages while presentation is unverified.
- Preserve pending dashboard requests and existing account authorization requirements.
- Extend sidebar lifecycle regression coverage. Live dashboard rendering and account transitions remain subject to qualification.

## Changes in 4.7.6

- Defer account-specific dashboard publication until account identity and client data have been verified.
- Mask unavailable account balances, profits, committed capital and managed positions.
- Retain pending dashboard requests during temporary client-data failures.
- Respect existing session and lifetime profit visibility settings in the sidebar.
- Invalidate presentation after client or ledger failures.
- Extend sidebar lifecycle regression coverage.
- Preserve all 37 configuration keys and existing journal formats.

## Changes in 4.7.5

- Added a native Microbot sidebar for runtime, inventory GP, available capital, managed positions, recovery holdings, realized profit and market diagnostics.
- Added an explicit Open Advanced Dashboard button independent of the existing Show History preference.
- Corrected dashboard visibility handling when logged-in client snapshots are unavailable.
- Added precise client snapshot failure diagnostics for missing player, inventory and GE offer data. Missing offer information continues to fail closed.
- Simplified the in-game overlay and added sidebar refresh timer cleanup during shutdown and hot unload.
- Preserved all 37 configuration keys and existing persistence formats.
- Compatibility with the reported sessionstest client variant still requires live verification.


## Changes in 4.7.4

- Preserve the existing automatic bank-funding prerequisite when initial market risk evidence is pending, including when adaptive market risk is disabled.
- Centralize the funding risk decision and extend regression coverage for unavailable and verified evidence.
- Preserve inventory-only capital behavior, manual capital controls, all 37 configuration keys and existing persistence formats.

## Changes in 4.7.3

- Automatic adaptive capital starts in a restrictive pending-evidence state instead of temporarily reporting an unrestricted 100% market ceiling.
- Failed initial downloads and degraded snapshots without persisted risk evidence retain the pending restriction.
- Market refresh restores persisted risk restrictions without counting startup as an independent recovery observation.
- Capital diagnostics distinguish pending evidence from an observed market restriction.
- Disabled adaptive risk and manual capital settings retain their existing behavior. All 37 configuration keys and existing journal and risk archive formats are preserved.

## Changes in 4.7.2

- Each validation JVM receives a separate temporary home and temporary directory.
- Explicit console-only logging separates synthetic regression output from live Microbot diagnostics.
- ValidationIsolationProbe verifies the isolated environment and active logging appenders before the existing regression suites run.
- Existing trading behavior, all 37 configuration keys and journal compatibility remain unchanged.

## Changes in 4.7.1

- Flow diagnostics distinguish insufficient liquidity from an unavailable lower secondary threshold.
- The first rejected flow example includes its retry status, including manual restrictions and eligibility for secondary review.
- Secondary review eligibility does not guarantee a qualifying or profitable offer. Existing liquidity, market risk, freshness, profitability and capital restrictions remain unchanged.
- All 37 configuration keys and the existing journal format are preserved.

[Illustrated user guide](docs/KSP_Standalone_GE_Flipper_Guide.md) · Setup, settings, overlay and dashboard screenshots

Keep two inventory spaces free. Scan mode is the default and does not walk or submit orders.
Enable **Execute offers** to use available GE slots (three F2P or eight members). Avoid changing offers, coins or stock while
it runs. Disable other trading plugins. Never run multiple instances on the same account.

The scanner downloads OSRS Wiki mapping, latest prices, 5m and 1h data. It estimates
net margin after a conservative 2% fee capped at 5 million GP per item.
Exemptions can make this estimate pessimistic. The optional deviation limit compares latest prices with
5m averages and 5m with hourly averages. In hourly mode, missing averages fail the manual deviation filter when enabled.
100 basis points means 1% ROI. GP reserve is excluded before applying the budget and item cap.
Bank funding is optional.

## Delayed market data

If the hourly response lags, the worker requests the exact last completed UTC hour.
**Ready - delayed 1h** permits the preceding aligned bucket for ten minutes after
the expected publication boundary, up to 7,800 seconds from its start. Refreshing
latest prices never extends that deadline. The 180-second snapshot limit still applies.

**Degraded - verified 5m only** requires the last completed five-minute interval,
positive two-sided counts, positive after-tax average spread and both latest prices
at most 120 seconds old. Data expires at the next interval boundary. The Flow floor
column uses the smaller observed five-minute count without extrapolation. Hourly
margin remains unknown. Deviation and drop checks use the five-minute averages.
Smart logout stays off while relying on this fallback.

For new entries, require at least 1,000 observed units on each side and twice the
normal volume threshold. Require at least 2 GP per unit and the higher of 2% ROI
or the normal threshold plus 0.5 percentage points. Limit deviation and drops
to 5% or stricter configured values. Use conservative pricing, half the usual
allocation and at most 0.5% of the slower side’s count. These restrictions also
apply to manual settings. A valid hourly report restores normal operation on refresh.
Without usable evidence the scanner stops proposing purchases. Repeated failures
are logged at most once per endpoint every five minutes.

## Automatic configuration

Automatic configuration starts on Balanced, including after an upgrade. **Enable Use manual capital settings if you need your saved budget to remain a hard trading limit.** The automatic budget can exceed that value. Advanced capital, Advanced market and Session each have an independent override. Switch automatic configuration off to use all 27 original settings. No saved values or journal records are rewritten by switching modes.

| Profile | Reserve | Item cap | Base ROI | Hourly flow per side | Quote age | Base stale time |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Conservative | 20% | 30% | 2% | 1,000 | 180 s | 20 min |
| Balanced | 10% | 40% | 1% | 500 | 300 s | 15 min |
| Aggressive | 5% | 50% | 0.5% | 250 | 450 s | 10 min |

Capital includes inventory GP plus managed exposure, excluding pending buy intents, zero-fill reviews and isolated reviews from the sum. The base budget equals capital less the rounded-up reserve. The latest realized loss adds five percentage points to the reserve and removes five from the item cap until a newer win. Item performance and available cash further limit allocation. Quantities use at most one unit or 1/100, 1/80 or 1/60 of slower-side hourly flow, whichever is larger, subject to affordability and buy limits.

Minimum batch net is the base budget divided by 400, 800 or 1,600 respectively, rounded down and bounded to 1–5,000 GP. High turnover shortens quote lifetime. Thin markets and weak performance favor cautious prices. Missing five-minute comparisons require valid hourly deviation and tighten filters. These heuristics do not guarantee fills or profits.

Open **Decisions** in history for current limits, rejection counts, the last top candidate and stale thresholds. Automatic timing starts with three minutes plus estimated remaining fill time rounded up, capped at twice the base time. Missing flow starts at the base time. Manual timing uses the saved interval. Automatic calculations never enable execution, funding, cancellation, repricing or logout. Retry limits and maximum loss always apply.

### Loss protection and drawdown

**Decisions** shows the peak of the realized capital chart, the current drop from that
peak and the largest GP drop so far. The starting point is the first completed trade
with a recorded opening trading balance. Add confirmed net results in settlement order
to that balance. Divide the current drop by the highest balance reached, including the
starting balance. Deposits, withdrawals and open profit estimates do not change this
measure. Without a starting balance, the percentage is unavailable.

Automatic capital management scales both the base budget and the per-item cap.
The minimum profit threshold still uses the base budget.

| Profile | Use 75% of normal limits | Use 50% of normal limits |
| --- | ---: | ---: |
| Conservative | 2% drawdown | 4% drawdown |
| Balanced | 4% drawdown | 8% drawdown |
| Aggressive | 6% drawdown | 12% drawdown |

At each threshold the lower limit takes effect immediately. Limits recover as realized
capital recovers. Existing commitments count against the reduced budget. The plugin
does not liquidate stock to reach it. Weak price history or confidence below 50 also
reduces the automatic allocation for that item by a quarter.

Three consecutive losing settlements across all items pause new automatic purchases and
new bank funding for 30 minutes from the third loss. Each additional consecutive loss
restarts that timer. The journal restores the deadline after a restart. Pending withdrawals,
sales, collections and reviews still run. Manual capital settings bypass the portfolio
pause, drawdown limits and extra market reduction. Item ranking, exclusion and the
per-trade loss limit still apply.

## Trade selection and allocation in 4.7.0

For multiple slots, the planner keeps up to one affordable alternative per open slot in each
category alongside the 25 highest-ranked quotes. This lets a different category use available
cash when the leading category is full. F2P fallback bids share the applicable F2P allowance
on members worlds. Category, stress, inventory cash and exposure limits still apply.
Only the next bid is sent, after the journal write and a second eligibility check.

Automatic Balanced and Aggressive entry pricing can move one existing GP of price improvement
toward the slower side when the other side trades at least twice as fast. At a tax boundary,
an ask can fall by one GP for identical after-tax proceeds. Both changes require a flat market
and positive hourly and recent spreads. Manual pricing is unchanged.
With Use Research Data enabled, at least eight matching verified receipts on either side can
discount an automatic candidate's ranking by up to 25% based on the weaker fill estimate.
This does not change the recorded proceeds or the minimum profit requirement.
For ongoing partial fills the automatic stale check can move one minute earlier or up to two
minutes later according to the observed pace of the current listing. Recovered and bank sales
do not use this adjustment.

## Opportunity scanning in 4.7.0

Each pass records the first rejection for each quote, with counts and a sample item ID per filter.
Primary counts describe unique quotes. Secondary counts describe retries and must be read separately.
When automatic market selection finds no eligible item and there is cash and a free entry slot,
the scanner rechecks up to 64 candidates from the same snapshot, prioritizing members items where allowed,
then higher liquidity. The retry normally requires the profile floor. A smaller bid can use half that floor
(500 / 250 / 125 for Conservative / Balanced / Aggressive) if three consecutive completed
five-minute observations include the latest bucket, midpoint and spread are stable, typical
flow supports the smaller floor, the hourly and recent margins are positive, and the item has
no applied risk reduction. Below the normal floor, size is capped at 1% of measured flow.
An F2P item at 2,500 GP or more with six consecutive completed buckets, at least 90% spread
stability and at least 500,000 GP/hour in slower-side turnover can use a retry floor of
375 / 187 / 100 respectively. The 1% order cap and the same hard checks still apply.
Manual market filters, five-minute-only data, defensive mode, falling trends, weak history and
poor item performance do not qualify for this retry. Both passes enforce the same profit, ROI,
freshness, price protection, position, exposure, loss and trade ownership checks.

The Decisions tab distinguishes the observed market ceiling from its application and the separate
realized drawdown limit. A recovery position keeps its cost committed while scanning continues.
The replay tests reconstruct the Earth rune balance and logged totals using synthetic quotes.
The 1,727-quote replay matches the report totals and 166,786 GP available. The export does
not identify the exact 243 item risk causes. New diagnostics group the observed reasons and
explain why retries ran or were skipped.

A verified multi-tick crash still closes the item immediately. When the prior rate is below
240 units/hour and hourly flow holds steady, a flat item with one sparse five-minute bucket
gets a 50% ceiling pending confirmation. A second sustained collapse closes it. A blocked item
can recover toward 75% during a 30–49% shortfall with stable prices, positive recent
margin and independent completed buckets. A rising F2P item can also recover with no material
drop, three consecutive recent observations, stable spreads, adequate confidence, positive
hourly margin and a price at or above its reference. Each 25-point step takes three qualifying readings.
Missing short-term prices alone supply no healthy vote. Execution estimates below eight
matching verified receipts remain informational. No settings or journal formats changed.

## Recovery holdings and slot capacity in 4.6.10

Verified holds stay in inventory without reserving any GE slot. The scheduler
can use all three F2P or eight members slots alongside up to eight holds.
Manual offers and stock awaiting an ordinary sale still need space. A recovery
relist can use a spare slot only when its price is profitable. An exact stock
mismatch or a competing offer for the same item requires reconciliation.

Managed capital includes remaining recovery stock at cost even after a partial
sale has returned more than the cost of the sold units. Net committed GP still
deducts verified proceeds. The budget, stress and concentration checks charge
the remaining investment until receipt verification. No expected proceeds are
spendable. Inventory GP after reserve remains the cash ceiling.

## Hold & Recover in 4.6.9

With stale cancellation and repricing enabled and a replacement remaining, the
worker checks a stale managed sale for a crash signal, sufficient hourly liquidity,
and fresh two-sided prices newer than this sale. The high price must be below the
ask and fail to beat the weighted purchase cost after tax. The worker verifies
ownership twice around the journal write. Only a confirmed cancellation and
verified stock and GP receipt release the slot. Manual orders and bank sales with
unknown cost are excluded.

Up to eight recovery positions can wait outside the active slot allocation. They
exclude duplicate purchases and retain net committed GP and remaining cost exposure.
A recovered price must clear both the average unit cost and the remaining transaction
cost after tax. The original ask is no longer a ceiling. Replacements use the existing
retry budget, a one-minute minimum after cancellation request and newer quotes.
A pending receipt or stock mismatch still requires reconciliation. Verified holds
allow Smart Logout even when there are no other managed offers.

## Concurrent offers

The worker tracks each transaction by ID. One item can have one managed position.
Manual offers occupy their slots and exclude their items from purchases. Multiple orders
can fill together. The worker serializes GE actions and verifies each collection against
inventory and GP before another collection or purchase. A sale may use a different free
slot from the original buy. Ready collections take priority after pending receipts and
submission checks. Equal-priority work rotates by transaction. An ordinary blocked resale reserves
one free slot for the stock. After a four-second deferral it retries the checks. Other
slots may buy while the held quantity matches exactly and spare slots remain.
A failed pre-dispatch sale check restores the held position and its retry count.
Once dispatch is uncertain the plugin requires review.
A REVIEW for verified returned sale stock or a blocked sale price reserves capital and
resale space. Other items can trade while its exact outstanding quantity remains in
inventory and no matching GE offer exists. Isolated purchases also permit unrelated trading. Other REVIEW states pause new purchases
while healthy positions can still settle. Verify missing
zero-fill refunds only after other positions have settled.

Keep the existing account journal. Startup restores all unfinished transactions from the
latest snapshot of each ID, including old single-slot journals. Avoid downgrading while
multiple trades are active because earlier versions only resume the last journal entry.

## Capital and item performance

The scanner subtracts observed purchases from the Wiki item limit. Each additional fill
counts for four hours from observation, including partial buys that were later cancelled.
Repeated snapshots and sales never consume the limit twice. Restarting replays the
account journal. This is a conservative local estimate. Manual purchases, purchases by
other plugins and limits shared across different item IDs are outside its scope.

The effective budget caps total committed GP across all slots. Open buys reserve
the full bid until collection. Held and selling positions reserve cost less collected
proceeds, floored at zero. For new bids, the budget and category checks use the greater
of that reservation and the cost of unsold units. Spendable GP is the smaller of inventory
after reserve and remaining risk budget. The item cap still applies independently. The planner funds minimum
viable quantities for as many eligible slots as the ranked shortlist can afford, weights extra GP by estimated hourly profit, ROI and liquidity,
redistributes unused shares from capped items, then rescans after each submission.
When planning four or more orders, the strongest allocation weight is limited to twice
the average of its peers. Minimum order sizes, eligibility and members priority still apply.
A missing partially filled bid reserves the full order while its managed value includes
at most verified purchase cost. Unconfirmed refunds never increase spendable GP. Slots can remain free when eligible items or GP run out.
The starting allocation is 75% for new or mixed results, 50% after a loss or while cumulative net is
negative, and 100% after at least three completed trades with positive net and a majority
of wins, provided the last trade was not a loss. Two consecutive losses exclude that
item from new buys for one hour after its latest loss. Existing offers still reconcile.
The item score starts at 50. It adds 25 × (wins − losses) / (flips + 2) and up to
±25 for recent ROI. Each successive settlement contributes 25% of the rolling ROI signal,
scaled so ±2% ROI reaches the per-trade bound. Missed forecasts subtract up to 30 points.
The score is rounded and bounded to 0–100. The ranking multiplier is
1 + 0.25 × (wins − losses) / (flips + 2) + (score − 50) / 500.

For matched trades, profit and time accuracy each average 100% minus absolute error
relative to the forecast, floored at zero per trade. Only profit shortfalls and time
overruns penalize selection. Each is capped at 100% and weighted 60% and 40% respectively.
Three neutral observations temper this penalty. After three completions, the item budget
percentage cannot exceed 50 plus the score and is further reduced by up to 25% for
missed forecasts. Trades without forecasts still contribute to realized performance.
The scanner also compares the estimate to realized net GP divided by total elapsed
trade hours for that item. Each timed completion contributes at least one minute,
including time offline. The adjustment is capped at ±20% and weighted by n/(n+4)
for n timed completions. Neither adjustment changes recorded profit.

Open history and select **Item performance** for sortable account totals by item,
including units sold, wins, losses, net GP, ROI on total cost, allocation and exclusion
end time in UTC. Only completed trades count. **Realized growth** shows cumulative realized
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

### Reading the market and managing exposure

The scanner keeps up to 12 completed five-minute buckets per item in memory. Refreshes of
the same interval replace its observation. Restarting or losing recent observations for
over 15 minutes clears the window. After three valid samples, **History trend** compares
the oldest and newest midpoints using a 1% threshold. **Stability %** divides the smallest
after-tax spread by the largest and returns zero if any spread was nonpositive.
**Confidence** scores sample coverage, stability, deviation and drawdown from 0 to 100.
It discounts ranking estimates and is capped at 50 on five-minute-only data. It is a
heuristic, not a probability. With normal feeds, automatic market settings clamp three
times the median slower-side five-minute volume between the profile floor and twice that
floor. Falling history or stability below 50% triggers more cautious automatic rules.

Automatic timing adds one minute for a partial fill or three when at least half the leg
has filled. A weak history caps the wait at the profile base. After three base intervals
of total exposure, the cap drops to half the base, with a three-minute minimum.
**Decisions** shows elapsed exposure from the original intent, including time offline.
For unchanged zero-fill bids at least three minutes old, the scanner compares the locked
GP against eligible alternatives. Confidence of at least 60 and more than 1.5 times the
current estimated hourly return shorten the automatic interval by a quarter before
rounding and bounds. A free item cannot displace a members-only bid in this check.
Comparisons never release GP or authorize an order.

**Item performance** compares original full-batch forecasts against confirmed results
for the same completed trades, including smaller partial purchases. Time is summed in
rounded-up minutes from intent to settlement. Older trades without forecasts still
count toward realized totals. They are excluded from both sides of the comparison.

## Session controls

With **Execute offers** enabled, the worker can approach the Varrock GE using Microbot's
GE route. This is the single destination supported by the 2.6.74 GE helper. It checks
distance, movement, login state, interfaces, combat, instances, Wilderness and PvP or
Deadman world status before walking. Walking, banker and clerk attempts back off
independently. A dispatched interaction must still produce a live interface. The worker
does not deposit unrelated inventory to make room. Use one account at a time.
Timing settings are clamped to 1–1,440 minutes.

* **Fund from bank** checks the balance between positions. A shortfall of at least 20%
  of the capped trading budget, or inventory at or below reserve, permits another check.
  After a bank attempt the worker waits five minutes before a routine recheck. It limits
  opening requests to three with increasing delays. Pending withdrawals always reconcile
  before any further withdrawal. **Decisions** shows cumulative confirmed bank funding
  separately from trading profit and shows reserved GP excluded from managed capital.
  Even in automatic mode, the funding target uses the saved manual budget plus reserve, limited by the per-item cap times free slots plus reserve when set. The plugin withdraws
  the shortfall up to the available bank GP. GP funding cannot authorize an item sale.
  Before withdrawal the journal stores both balances and the amount. On restart a pending
  transfer requires a live bank snapshot. If the automatic opening timeout expires, open
  the bank manually. A restored request allows three seconds for balances to synchronize before
  treating mismatched readings as final. If funding is disabled, open the bank manually.
  Matching deltas confirm receipt even after restart. Unchanged balances after 12 seconds
  defer another funding check for five minutes. Conflicting balances block execution for review.
* **Cancel stale offers** requests one abort after the effective stale interval without progress.
  The plugin checks slot, item, side, quantity, price, fill, value and available widget action.
  A missing action leaves the order untouched. An unconfirmed abort moves to review after 15 seconds.
  A zero-fill cancelled buy gets a cooldown equal to the base stale interval. The exception
  below allows a brief comparison after a verified automatic cancellation.
* **Reprice stale offers** requires **Cancel stale offers**. The existing switch now
  covers both buys and sales. It defaults off. The maximum defaults to two per side (0–10).
  For 30 seconds after an automatic zero-fill cancellation and exact refund, the scanner
  can consider a higher strategy bid with a newer low observation on a flat or rising market.
  It cannot increase quantity and must win the normal ranking with all risk filters applied.
  Each buy has a new journal ID linked to the previous attempt. Restart, pause, logout,
  world change or an unexplained GP change drops the retry opportunity. Confirmed
  sibling debits and settlements accompany the checksummed transaction snapshot.
  On restart the plugin restores only open debit IDs matching the world and balance
  checkpoint. An in-flight action must reconcile against its recorded starting GP.
  Older journals retain the original balance check. Retry permissions are session-only. Partial buys go to sale.
  Only automatically aborted sales with verified GP and returned stock qualify for resale.
  Both retry paths require confidence of at least 40. Weak history blocks higher bids.
  When resale retries remain, the worker checks for a newer high observation, a lower
  strategy target and at least 25% stability when measured before cancelling the sale.
  It checks again before resubmission and raises the target if needed to respect
  **Maximum loss per trade (GP)**. The default is zero.
  The limit uses confirmed proceeds plus projected remaining proceeds after estimated tax,
  less actual purchase cost. If no lower price fits, the trade stops for review.
  The limit applies at submission and cannot guarantee the realized result.
* **Smart logout** is opt-in. Automatic timing checks eligibility after three unchanged
  minutes for Conservative, two for Balanced and one for Aggressive. Manual timing
  retains the configured wait. The plugin closes the GE and verifies every managed
  offer, the account and active profile again. A changed fill restarts the timer. Stale handling
  takes priority. The offline maximum defaults to five minutes. At 5% participation, estimated
  fill time in seconds is 72,000 × remaining units / side volume per hour. The plugin caps
  rest at the shortest estimate across all managed positions and 15 seconds before the stale check. It stays online for waits
  under a minute, missing or old quotes, low liquidity and crash signals. The one-minute
  minimum only gates departure. An already scheduled countdown can finish normally.
  The status identifies the limiting slot and reason when a market check blocks logout.
  Once offline, quote expiry, feed gaps, liquidity changes and revised fill estimates
  leave the scheduled return time intact. A recorded cancellation or terminal offer,
  or a material price drop meeting the crash threshold on fresh two-sided quotes
  with hourly data, can trigger earlier return. The log shows the decision, remaining
  time, planned deadline and observation at departure confirmation, on the first
  blocker, approximately once per minute and at return. A confirmed logout permits one
  return attempt through Microbot on the original profile and world. Profile changes, pause,
  shutdown or disabling execution while offline cancel the return. Restarting while offline
  requires manual login. Only the initial login screen or Jagex Play Now screen can
  start the single return request. Input ownership, another login, profile restrictions,
  authentication prompts and cooldowns prevent submission. Microbot handles the login.

  After a scheduled login, the plugin waits for the original account, profile and
  world, then reopens the GE even if all slots are occupied. It verifies the open
  interface and gives missing slots up to ten seconds to load. After three unsuccessful
  attempts, open the GE manually to continue. Changes in fills and completed offers
  go through the normal scheduler and receipt checks before monitoring resumes.
  The online timer starts after this check. The overlay displays the time until the
  next logout eligibility check in MM:SS. New offer activity restarts the delay.
  Market, profile and interface checks can still defer logout.

  Manual and unexpected logouts never start an automatic return. The log reports
  possible inactivity when the last observed mouse and keyboard idle counters both
  reached 90% of the client timeout. This is diagnostic evidence only. The plugin
  leaves the timeout unchanged and never simulates input to prevent an idle logout.
  Smart logout can remain ineligible, including when there are no managed offers.

  During a confirmed Smart Logout the window title shows the pending offer sides and
  remaining time, for example `KSP Flipper | Waiting for buy and sell offers | 04:32`.
  Each worker tick reads the current return deadline. The title switches to
  `Logging back in...` during the return attempt. Login, pause, cancellation and
  shutdown restore the previous title if the Flipper still owns it. A competing
  title change takes precedence for the rest of that wait.

## Dashboard and recovery

Enable **Open dashboard and history** using the existing showHistory key.
Closing the window releases its Swing components and stops dashboard refresh work.
Toggle the setting off and on to reopen it. Trading continues independently.
The header stays visible across tabs. Session profit and lifetime profit count only completed
journal transactions. Realized GP/hour uses session runtime, including recovered runtime.
The session win rate divides profitable flips by all completed flips, including break-even trades.
Green indicates gains and red indicates losses. Sorting uses raw numbers. CSV exports follow the visible sort order, filters and column order. Transaction exports append evidence fields to the original columns.

**Performance** opens first. Inventory and available trading GP use the latest inventory snapshot.
Committed GP includes unresolved reviews. Total managed GP excludes pending buy intents and isolated reviews.
Archived spend shows historical purchase costs separately from active exposure and realized results.
The period table totals completed purchases and collected proceeds. Weighted ROI divides realized GP by
total purchase cost, while mean ROI gives every flip equal weight.

Both charts advance by settlement in chronological order.
Realized capital growth starts at the earliest settlement with recorded opening capital and tracks subsequent
realized results, excluding external transfers. Older flips still count toward lifetime profit.

**Est. open profit** projects the entire outcome of managed positions at their offer limits
after estimated tax. It includes collected proceeds, uses actual costs for purchased units
and assumes remaining live buys fill at the bid. Terminal buys include only filled units. Pending sale receipts use the sale limit.
Unconfirmed buy intents and reviews are excluded. Estimates never enter realized results.

The **Managed slots** tab lists open positions, fills, prices, repricing counts, review reasons and GP exposure.
Performance includes session, rolling 24-hour, 7-day and 30-day windows, calendar day,
Monday-based week and month in UTC, lifetime and item membership groups. Scroll right
to compare best and worst items by total net, verified buy and sale times in seconds,
recovered transactions, pending reviews, forecasts, matched realized GP and separate
bank-sale proceeds. Windows use the latest transaction timestamp. A recovered flag records
a managed trade leaving REVIEW. Counts use the latest state of each ID. Legacy rows
without timing or membership evidence leave missing durations blank and use Unknown
for item membership. Buy timing runs from intent to confirmed purchase collection.
Sell timing runs from the first sale submission to final settlement, including retries.
Utilization divides managed exposure by inventory GP plus managed exposure. It excludes
unconfirmed bids. Export summaries from Performance and Item performance.
Opportunities shows up to 25 eligible entries. With **Allow members items** enabled on a
members world, members-only items rank first, with F2P fallback. Within each group, estimated
GP/hour ranks higher first and lower item ID breaks ties. Eligibility and risk checks apply
before ranking. Allocation can use fewer slots to retain an affordable members bid. Column sorting is local to the table and cannot change order selection.
The snapshot time is UTC. The table refreshes at most once per five seconds during ordinary
scanning and can refresh after transitions. Hover over the snapshot label for rejection
counts and the top candidate’s historical margins. The table is read-only and can retain
an earlier timestamp while paused. An existing order always takes priority.

An unfinished trade records the session start and elapsed seconds at transaction changes.
After login, an unfinished trade determines the session window. A newer valid checkpoint
from another trade in that session can supply the saved runtime, even if it has settled.
The dashboard refreshes the session rate each worker tick. Time after
the last saved change and before restart is excluded. Older trades without this checkpoint
still reconcile with a fresh session clock. No login profile or login request is persisted.

## Recovery and accounting

Managed slots displays the review reason, recovery state, committed GP and counts of
reviews and pending collections. A fully sold offer can collect into an existing coin
stack even with no empty inventory slots if the gross proceeds fit.
Each delayed collection stays eligible for verification across disconnects and restarts.
On the original world, two fresh readings must agree on the exact inventory and GP
receipt, with no matching offer in any slot. The journal tracks
verified debits, refunds and proceeds from other trades against each pending balance.
Unexplained changes or competing claims on the same GP stay in review. Recovery never
repeats collection or authorizes a replacement bid. Recovered purchases remain stock
until a sale settles.

The account-name journal lives under ~/.runelite/ksp/standalone-flipper. Each change writes a cumulative
snapshot with a checksum, an atomic replacement and a previous-file backup. An observed order must
match slot, side, item, price, quantity and monotonic fills. The game exposes no unique order ID, so
a manually recreated identical order cannot be distinguished. After restart, a recorded successful dispatch still requires an exact matching offer.
The plugin never automatically repeats an interrupted submission. Unconfirmed intents,
conflicting stock and missing offers without the evidence below require manual review. A recorded collection
can settle after restart if its offer disappeared and the exact stock and GP receipts agree. Partial buy cancellation can sell
only the confirmed stock. A replacement starts with zero fills and only the remaining stock. The
journal carries prior sale totals forward. Manual cancellations with returned stock require review.

### Returning offers and bank receipts

A missing managed offer can resume when two matching client readings at least 750 ms
apart agree on the original world, side, slot, item, limit, quantity and cumulative fills.
The journal must show an observed, dispatched order. Legacy rows require an identical
prior order and recorded world. A pending abort, duplicate offer, conflicting stock,
unconfirmed submission or ambiguous GE history cannot authorize restoration. A restored
terminal offer goes through normal collection checks. A partial buy or sale retains
its original transaction ID and prior totals.

Bank receipt verification requires a recent live bank baseline captured before collection
(within two minutes, same account, world and bank epoch), a cleared slot, no matching
offer, and two consistent fresh bank readings. Stock must increase by exactly the outstanding
quantity. A bank GP credit additionally requires the exact terminal offer at the baseline,
unchanged inventory GP and a valid refund or sale amount. A bank credit does not advance
inventory GP baselines. Without this evidence the transaction remains unresolved.

Verified bank stock reserves its cost while other items can trade. Withdraw exactly
the indicated amount and reopen the bank for verification. The live inventory quantity
and restored bank baseline must both match. Close a manually opened bank afterward.
Alternatively select the verified receipt under **Bank stock** and confirm the exact
withdrawal. Managed stock keeps the original cost basis, sale limits and retry policy.

### Optional sale of existing bank stock

With execution on, open the bank near the GE when there are no active trades.
Verified recovery holdings may remain in inventory. Select
**Bank stock** and choose one item, quantity and the displayed price. Confirm only
stock you intend to sell. Select Note mode at the bank for multiple non-stackable units.
No blanket liquidation or inventory deposit is performed. Authorization is bound to
the displayed account, world, bank opening, item, balance and price. The request expires
after 60 seconds. A free slot, inventory room, current quote, membership and item checks
are required. The journal stores the intent before withdrawal. The plugin checks for an
exact bank decrease and inventory increase on two fresh readings before proceeding.
An interrupted withdrawal is never automatically repeated. Reopen the bank to reconcile.

Existing stock has no verified purchase. Its bank units and collected GP appear separately
in Transactions and Performance. The sale uses the confirmed price without automatic
cancellation or repricing. A verified collection archives the sale. Unsold units from a
manual cancellation stay in inventory. These sales do not change flip profit, ROI, buy
limits, forecast accuracy, drawdown or item ranking. Ordinary trading can resume after
settlement. Disable execution to stop new orders.

### Missing zero-fill buys

With **Execute offers** enabled, a REVIEW with reason “Missing offer or unexpected stock”
can recover when there is no recorded fill, cost, proceeds, abort or terminal state.
After at least 15 seconds in review, the plugin checks all GE slots and then opens the
bank for a read-only stock check, even when automatic GP funding is off. Start near the
GE clerk and banker. Each view must remain clear over multiple readings spanning at least
three seconds. The account, world and inventory GP must match, with no matching stock in
inventory or bank. The plugin checks again before writing the archive.

Multiple zero-fill reviews share a read-only GE, inventory and fresh bank check. A journal
checkpoint must identify the verified outstanding debits on the current world. The inventory
increase above that checkpoint must equal exactly one combination of those bids. Each verified
archive advances the checkpoint by that bid in the same journal write, so restarting cannot
reuse the refund. Stock conflicts keep the affected item reserved. Empty slots, an unverified
bank deposit, missing evidence or ambiguous combinations cannot establish a refund.
The worker logs each unresolved item and retries after a minute. To resolve an independently
verified full refund, disable **Execute offers**, reopen the bank, then select the row in
**Transactions** and choose **Archive reviewed trade**. For a legacy record choose
**Manual settlement**. After the last blocking archive, the next trading cycle rechecks
opt-in bank funding within the existing limits.

New buys save actual inventory GP before dispatch. For older journals, the plugin can use
recorded opening capital only when the reserve is zero, the value is positive and below
the budget, and it exactly matches current coins. This assumes unchanged capital settings.
Conflicts or a one-minute timeout leave the transaction in review. Inspect it under
**Transactions** before using the existing manual archive option.

For a v2.0.1 missing zero-fill buy with neither balance saved, independently verify
the original inventory GP and full refund in your logs. If either is unknown, leave it in REVIEW.
Enable **Execute offers** and **Open dashboard and history** near the GE with the bank closed.
In **Transactions**, select the REVIEW row and click **Archive reviewed trade**.
Enter the original pre-buy GP as digits without commas. Confirmation applies only to that
transaction and expires on restart. The amount must match inventory and cover the order.
The same live GE and bank checks still apply. Read the status below the table for any
conflicts. After resolving a conflict, close the bank and confirm again.

Success preserves the REVIEW entry, appends an ARCHIVED snapshot under the same ID,
and excludes the item for the stale interval across restarts. Other items can scan again.
Recovery never collects, cancels or resubmits an offer, moves funds or books profit.

### Purchased items missing after a disconnect

With **Execute offers** enabled, the worker checks eligible fully filled purchases
together. It can close the GE, open the bank for a read-only check and close a bank
it opened. This does not enable bank funding. It requires two consistent readings
from a fresh bank snapshot. If you already opened the bank, close it after inspection.

A missing buy can return to held stock when the journal has a matching terminal
purchase, a verified full debit on this world, the exact remaining inventory GP,
the complete purchased quantity in inventory, no matching bank stock or offers
and a cleared slot. A pending collection still uses the receipt checks above.
The GE history list can show matching items but cannot identify a managed order.
A visible history item never authorizes settlement.

When no purchased stock is in inventory, eligible full-price buys can stay in REVIEW
with their exposure reserved and item excluded. **Managed slots** shows isolated
reviews and the bank quantity observed. Unrelated trades may use the remaining budget
and free slots, up to eight active positions plus eight recovery holds. A matching offer, returning stock,
world change or logout invalidates isolation. No missing purchase is marked sold.
Use the manual process below only for independently resolved transactions.

Disable **Execute offers** and keep the plugin running. Check the GE and your actual
trade history. Leave the bank closed for two seconds, then open it yourself. In
**Managed slots**, select one purchased REVIEW and click **Review selected purchase**.
The **Archive reviewed trade** button on **Transactions** opens the same inspection.
The plugin reads the live bank without withdrawing, depositing or claiming stock.
A matching offer or stock in either container blocks the archive.

Check the recorded fills, cost, GP evidence and transaction ID. Missing items and
empty slots cannot establish a sale. Keep the trade in REVIEW if its outcome is
unknown. Only if you independently resolved it, confirm the archive within two
minutes while keeping the bank open. The plugin checks the evidence again, appends
an ARCHIVED record and releases only that transaction's exposure. It never credits
GP or changes prior profit. Repeat separately for any other resolved transaction.
Preserve the journal and its backup.

Use the **Transactions** tab for sortable history. Type a filter and press Enter.
Export writes visible rows to a new file. Time windows are rolling 24 hours and 7 days.
The sale field is the API value. Received GP is the verified inventory or bank receipt during collection.
Tax is blank if the field and received amount coincide. No second estimated fee is deducted.
Net and ROI use verified purchases and sales. If a cancelled buy fills four of ten units,
the trade can complete once all four units sell and both the refund and sale receipts match.
Zero fills, unresolved stock and mismatches contribute no profit. Previously closed cancelled
records retain their original classification. Simultaneous external coin changes
can invalidate this measurement. GP/hour uses plugin uptime. Projected stock profit uses the target price.

At 256-record boundaries the journal removes superseded trade snapshots. It retains each
trade outcome, non-trade records and fill observations for trades still within the four-hour
window. The file continues to grow with lifetime history. Startup reads the latest state,
statistics and buy-limit history from one checksummed snapshot.

Invalid active capital, quantity, pricing, loss and exclusion settings pause new purchases and
funding. Correct the setting shown in the status. Pending transfers and owned offers
continue to reconcile. The scanner rechecks eligibility after saving an intent.

## Research settings persistence in 4.6.7

The Research panel displays the active account’s saved daily loss limit and concentration
caps. Refreshes update untouched fields and preserve edits. Confirmed changes continue
saving after the window closes. New bids and bank funding pause during verification or
if the saved risk settings cannot be verified. Existing risk files and trade records
keep their formats.

A separate checksummed account file stores valid item selections and manual Virtual GP.
An inventory balance is never saved as an override. See the [Research walkthrough](docs/KSP_Standalone_GE_Flipper_Guide.md#use-research-in-470).

## Inventory-based paper capital in 4.6.6

### Set Virtual GP

1. Open **Research** after login. **Virtual GP** follows the latest verified
   inventory coin stack. With 450,762 coins and 18,290 GP already committed at
   the GE, the field shows `450762`. Bank GP and GE commitments are excluded.
   The plugin does not deduct committed GP a second time.
2. Type a different amount for a manual experiment or backtest. The field keeps
   your edits until you press **Escape** in it to follow inventory again.
   Changing the field or inventory leaves a running experiment alone.
   **Start paper** starts a new manual experiment. Use **Resume paper** to
   continue an existing one.
3. A blank automatic field means the inventory is unavailable. A verified empty
   stack shows zero. Wait for a positive balance or enter a manual amount.
4. Open **Auto paper** for the separate account simulation. The progress line
   shows the last sampled inventory, free and reserved GP. Pending bids and
   held items reserve their cost across all items. The simulation shares free GP
   across up to three F2P or eight members positions, with a 40% per-item ceiling
   for new bids. A manual field override does not change this pool.
5. On upgrade, the simulation retains existing positions. If they exceed the
   current balance or slot count, new positions wait until enough capital and
   slots are free. Only fresh market evidence can record a fill.

Account paper orders use a verified coin snapshot no more than 15 seconds old.
Without a positive balance, new bids pause and existing holdings can still sell.
The account simulation rebuilds reservations from the saved virtual positions
before each batch. No inventory amounts enter the public comparison store.

## Research controls in 4.6.5

### Choose which research affects live trades

Open **Plugin settings → Research & Intelligence**. For standard automatic flipping
with background simulations, keep the defaults. Check **Decisions → Intelligence**
after changing settings. A new decision uses the updated settings. Existing offers
keep their journal entries and follow the normal settlement and repricing rules.

| Setting | Default | What enabling it does |
|---|---|---|
| Automatic Paper Trading | On | Runs virtual wallets. Turning it off keeps saved positions and lets public data collection and manual experiments continue. |
| Use Research Data | Off | Applies historical profile scores, sizing and portfolio correlations. |
| Adaptive Pricing | Off | Adjusts baseline price offsets using eligible profiles and validated strategies. |
| Adaptive Offer Timing | Off | Applies duration estimates and verified execution feedback to automatic timing. |
| Adaptive Market Risk | Off | Applies the observed market and item ceilings to automatic capital. |

The switches work independently. You can try pricing without turning on market
risk. Manual overrides still take precedence. Live quote checks, individual crash
protection, reserves, concentration limits, realized loss limits and transaction
recovery remain in force. No switch authorizes live offers.

The original 32 keys remain unchanged. The five new keys are
`automaticPaperTrading`, `useResearchData`, `adaptivePricing`,
`adaptiveOfferTiming` and `adaptiveMarketRisk`. Research → Risk shows
the observed market independently of the applied budget. Earlier release
descriptions below describe the corresponding models when enabled.

## Market risk calibration in 4.6.4

Use **Research → Risk** to inspect F2P and members-only restrictions separately.
Each pending or counted contributor shows its item ID, name, reason, material price
decline in basis points, reference and current flow, weight and evidence duration.
The screenshot replay uses synthetic volumes to reproduce 73 of 152 stressed items
and one healthy observation. The original individual quotes were unavailable.

## Capital recovery and automatic paper trading in 4.6.3

Market recovery counts fresh two-sided observations across staggered polls, once per
recovery step. The overlay reports entry restrictions. A protected sale retains its
reservation while new buys check each available slot and revalidate it before submission.
Hard stops, exposure ceilings and loss limits remain in force.

**Research → Auto paper** restores account-specific virtual wallets and discovers
eligible items on the first healthy snapshot. It runs with the dashboard closed and
with live offers enabled or disabled. The manual experiment and four-hour strategy
validation remain independent. No automatic paper order reaches the GE.

## Live regression fixes in 4.6.2

- **Decisions** and scan logs distinguish inventory GP from spendable GP.
  With 441,762 inventory GP and 18,290 committed, Balanced manages 460,052 GP.
  Its normal 10% reserve rounds up to 46,006 GP, leaving 395,756 GP before
  further restrictions. A market pause can still reduce that figure to zero.
- Automatic capital can recover in 25-point steps toward a partially restricted
  market ceiling. Each step still requires three observations at least five
  minutes apart with 20 fresh healthy items. Individual item gates, hard stops,
  loss protection and manual limits remain independent.
- An unchanged stale sell offer without a safe repricing option yields to other
  slots. A fill, changed slot or terminal offer immediately takes precedence.
  Smart Logout may wait one minute on a protected sale despite price deviation
  or a due stale check. Fresh prices, liquidity, crash, imminent fill, account,
  login and interface checks still apply. No sale price is changed by waiting.
- Strategy evaluation uses 48 five-minute samples. Portfolio correlations and
  long-term reports continue using hourly history.

## Release qualification in 4.6.1

- Journal replay and new writes reject invalid withdrawal intents and changes
  to the outcome or amounts of a finished transaction. A replacement bid has
  its own transaction ID. Existing schema 2 and 3 readers and all 32 settings
  remain in place.
- Manual virtual experiments and capital samples compare their last saved
  snapshot under separate account file locks. This prevents a worker from
  overwriting a newer snapshot after a reload. Starting a new experiment
  explicitly replaces the previous experiment. Research locks never lock
  the trading journal.
- Shutdown releases the closed market feed after the active tick leaves.
  Tests exercise repeated stops, interrupted partial collection during legacy
  migration, withdrawal commit boundaries and overlapping research workers.
- This is a release candidate. Keep all journal files together. A missing
  commit receipt with an existing mirror still blocks recovery because the
  plugin cannot establish which generation committed.

## Integration audit in 4.6.0

- Automatic baskets share one stress allowance. Each position consumes its own
  severe shock rate, including the liquidity penalty. Manual capital keeps the
  existing limits. Research reports show the remaining cost basis at risk
  alongside GP still reserved.
- The script checks saved loss and concentration limits again after writing a
  buy or funding intent. Changed or unreadable limits pause entries until
  reapplied or reloaded. Automatic funding waits for a usable feed.
- A cancelled withdrawal before dispatch records BANK_UNCHANGED with
  dispatch=NOT_SENT. After dispatch, confirmation still requires both GP
  movements. Replay checks the pending amount, balances and deadline before
  adding a receipt to funding. Keep the original journal and backups if
  recovery reports a mismatch.
- Initialization errors retry after 30 seconds. The unload test exercises the
  loader hook, an interrupted test feed and Microbot executor disposal in a
  headless JVM. It does not exercise a live client's menus or plugin manager.
- Automatic sampling and manual virtual experiments continue on feed updates
  independently of the dashboard and Execute offers. Virtual results can inform
  eligible entries. Verified execution failures can veto a strategy offset.

## Long-running reliability in 4.5.0

- The market scheduler checks a monotonic deadline every five seconds. Successful
  cycles wait 60 seconds. Consecutive failed cycles wait 60, 120, 240, 480 and
  then 900 seconds. A successful refresh resets the delay. Existing freshness
  and volume deadlines still apply to retained data.
- A separate watchdog checks every ten seconds. It interrupts an overdue download
  after 90 seconds and restarts a terminated polling schedule. It reports slow
  processing and long script ticks without launching concurrent GE actions or
  interrupting journal writes. A non-interruptible operation can still require
  a client restart. Closing the plugin stops both scheduled tasks.
- Each HTTP body is limited to 8 MiB. Mapping and latest prices are limited to
  50,000 rows each. Automatic discovery ranks its top 64 with a bounded queue
  and keeps the existing rotation. Expired four-hour fills are swept even for
  items no longer scanned. Unchanged profile and risk snapshots can skip writes.
- The hourly public archive keeps the current hour and up to 720 prior buckets,
  removing the oldest first above 96 MiB. The budget applies only to numeric
  hourly files. Account history is separate. Duplicate journal fields and
  decreasing cumulative fills, cost or proceeds are rejected. The journal
  limits individual files to 64 MiB and retains one rolling damaged copy for
  new repairs. It never evicts completed trades to make room. Capacity or
  unverifiable state can pause trading and requires operator attention.
- A collection in progress during restart, logout, pause or missing client data
  must pass delayed receipt checks even within the usual ten-second window.
  No offer is resubmitted based on a missing slot. Research remains independent.
- **Research → Refresh report** includes retry timing, watchdog counts, hourly
  storage, script CPU, tick duration, JVM heap and tracked limits. LongSessionTest
  and MonthSessionTest advance a synthetic minute clock through seven and thirty
  days of repeated outages, risk shocks and research activity.

## Adaptive risk and capital protection in 4.4.0

**Research → Risk** reports market breadth, current restrictions and hypothetical
losses. Automatic capital applies the tighter of the existing drawdown ceiling
and the market ceiling. Manual capital keeps the existing settings. No new keys
or journal fields are required. No risk signal sells, cancels or reprices an order.

- The public worker compares the latest low price and slower-side liquidity with
  moving references. Each qualifying update gives the latest value one eighth
  of the weight. Both price stamps must advance and the older stamp must move
  at least five minutes. References restart after a day without observations.
  Restrictions can tighten on any fresh hourly-backed refresh. Price shocks also
  use short-term and hourly drawdown. A one-GP move alone cannot trigger a
  market shock. Raw price checks for individual order entry remain in force.
- A stressed or falling market or 30% flow decline caps a new item allocation at
  75% of normal. A 5% price drop or 50% flow decline cuts it to 50%. A 10% price
  drop or 75% flow collapse blocks new bids for that item. Existing filters,
  exposure limits, loss limits and members-first ordering still apply.
- Breadth uses at least 20 fresh items with reference flow of at least 500 and
  reference low of at least 10 GP per market. Each item contributes the weight
  `min(4, floor(sqrt(reference flow / 500)))`. A material
  decline of at least 10% counts immediately. Moderate drops and flow shocks need
  observations at least five minutes apart. Re-reading one volume bucket cannot
  confirm a shock. When confirmed weight reaches 10%, 20% or 40% of total weight,
  the automatic market ceiling becomes 75%, 50% or zero. Members-enabled worlds
  use the members-only ceiling and respect the F2P ceiling on fallback buys.
  Other worlds use F2P only. Legacy pauses carry over to both markets.
  Zero also pauses new automatic bank funding. Pending receipts still reconcile.
- Recovery adds 25 percentage points after three clean observations at least
  five minutes apart. A new adverse reading or a gap over 15 minutes resets progress.
  Normally each step requires 20 healthy items. With no confirmed distress and
  at least 20 liquid F2P items, after six minutes the requirement falls to
  `min(20, max(3, ceil(liquid / 20)))`. Pending shocks cap sparse recovery at 25%.
  Expired hourly data is rejected. A verified five-minute fallback can recover
  from zero to 25% only, with 20 healthy items per step, no adverse moves and
  fresh two-sided prices. It never advances individual item recovery. Public state persists in market-v1/risk-v1.bin
  using a file lock, gzip integrity checks and atomic replacement. Inactive items
  expire after 30 days. A damaged snapshot is backed up and recovery starts at zero.
  Storage errors pause automatic entries while research and settlement continue.
- Stress tests use the greater of reserved GP and outstanding cost per trade.
  Model losses at 10% and 20%, plus one percentage point per five points removed
  from each item ceiling. Display aggregate losses rounded up to whole GP. The severe allowance is
  14%, 18% or 20% of managed capital for Conservative, Balanced or Aggressive.
  New bids must fit remaining loss capacity at their own stress rate. The budget
  is recalculated before dispatch and after each commitment. These assumptions
  are scenario parameters. Actual losses can exceed them.

## Adaptive execution intelligence in 4.3.0

Open **Research → Execution** to see account-specific first-offer forecasts.
The plugin saves the forecast before dispatch and scores a full fill as 1 or a
cancelled zero/partial fill as 0 only after direct collection reconciles. A sale
requires a verified entry and fresh market data. Unresolved receipts, review
recoveries, replacement offers, bank sales, paper trades and legacy records
without a forecast supply no new labels. A previously verified buy remains valid
if its later sale needs review.

- The account journal stores optional forecast and receipt metadata. Restart
  rebuilds each group from the latest transaction snapshots. Each group uses
  up to 32 observations from 30 days for one item, side, market regime, pricing
  profile, manual/automatic market mode and effective strategy target.
- Five-minute-only, missing-flow, unknown-trend or stale quotes are ineligible.
  Weak history, a drop of at least 3% or confidence below 50 means stressed.
  Otherwise the existing trend determines rising, falling or stable conditions.
- Estimated probability is (full fills + 2) / (receipts + 4). Brier score averages
  squared errors using each original probability. It measures forecast accuracy
  under observed cancellation behavior. No claim of guaranteed fills is implied.
- At eight receipts, automatic timing can move the stale check one minute later
  at 75% or higher, or one minute earlier at 35% or lower. Stable, untouched
  offers only. Existing limits, manual timing, progress protection, better
  alternatives, defensive settings and cancellation permissions still apply.
- Rollback suppresses a validated strategy adjustment on future entries if a
  matching stable buy or sell group has at least eight receipts and its estimate
  is at most 35% or trails a baseline with eight receipts by 15 percentage points.
  Eight or more eligible completed positions with negative combined net and a
  majority of losses also trigger rollback. Evidence ages out on the same window.
  No open order changes price because of rollback. No research action submits an order.

## Autonomous strategy evaluation in 4.2.0

**Research → Strategy evaluation** compares up to 256 fresh items by slower-side
liquidity using a rolling five-minute archive. It runs on the market worker
during execution, REVIEW and Smart Logout, including when the dashboard is closed.
It makes no additional network requests or GE calls.

- Each item needs 48 consecutive five-minute observations with both quote clocks advancing.
  Balanced and Aggressive each test 75%, 100% and 125% of their usual inward price
  steps. Conservative has no inward step. Each 12-sample block starts afresh with
  100 million virtual GP per variant. The paper simulator applies tax, delayed
  fills, volume participation, four-hour buy limits and timed exits.
- Score in GP equals realized net less peak-to-trough drawdown and ending stock
  downside. Drawdown includes open losses marked at the observed low after tax.
  Unsold gains earn no credit. Ending losses receive an additional penalty.
- Train on block 1 and test on 2, then train on 2 and test on 3, then train on 3
  and test on 4. Require the same unique challenger in all three training blocks
  and three successful tests. In each comparison both variants need at least two
  closed cycles. The challenger needs a positive score and an advantage of at
  least 5 GP or 5% of the absolute baseline score, whichever is greater.
- Only a qualifying new entry with positive recent research, automatic market
  settings, flat trend, confidence of at least 60 and healthy market history can
  use a validated target. Move 40% toward it, at most ten percentage points within
  the existing 75–125% range. The result expires after 10 minutes. Original and
  adjusted profit checks apply even after basket resizing. Members priority,
  exposure limits, retries, exits and journal settlement remain independent.
- The local market-v1/strategy-5m/strategy-v1.bin cache contains the latest trials. Restart
  reuse requires the same model version, item identity and SHA-256 digest of all
  inputs. A corrupt file is rebuilt from the archive. Missing evidence or a cache
  failure leaves existing pricing in effect. Results are historical simulations.
  Sampled prices cannot establish queue position or guarantee fills.

## Portfolio optimization in 4.1.0

The planner evaluates the eligible shortlist of up to 25 items. It reserves minimum
profitable orders before distributing the rest. On a members world with members items
enabled, the first choice favors eligible members items. Among feasible combinations
it prefers wider slot coverage, then compares adjusted GP/hour. The displayed GP/hour
remains the execution estimate. **Decisions → Portfolio weights** shows the extra
multipliers used to select and size the order.

- **Return** uses the latest 32 verified full sales per item in settlement order.
  At least four must be within 30 days. Bank sales, recovered positions, partial sales
  and unconfirmed transactions do not qualify. Each return is net GP divided by cost,
  clipped to ±25%. Subtract the root mean square of negative returns across the sample
  from mean return, multiply by five and bound the result to −35% through +15%. The
  adjustment is weighted by n/(n+8). Positive evidence raises priority and relative
  weight while existing quantity and capital ceilings still apply.
- **Liquidity** compares 1% of the slower side's hourly turnover at the bid price with
  available GP divided by open entry slots. The square root of that ratio is bounded
  to 0.60–1.00. A smaller value reduces the preferred position size.
- **Diversification** uses up to 48 hourly returns from the local public archive.
  Once an hour the market worker indexes up to 4,096 items by liquidity. Only pairs
  with at least 12 aligned returns from adjacent UTC hours, nonzero variation and
  evidence in the current or previous hour can qualify. Gaps stay missing.
  A positive correlation of at least 0.80 reduces the weight by half the correlation,
  scaled by the open position's exposure up to one equal share of available GP.
  For previously selected bids in the same plan the full reduction applies.
  The strongest overlap applies once. Missing or stale evidence is neutral.
- **Limits** apply across the entire plan. Two bids in one category share the same
  remaining category GP. Extra GP from a capped order is redistributed where whole
  units fit. Risk reductions preserve the minimum viable quantity within hard limits.
  Manual capital settings disable the three new multipliers. Existing reserves, user
  caps, buy limits and pending exposure still apply. The plan submits at most one bid
  before recalculating. It never forces a sale to rebalance the portfolio.

Automatic research and account paper experiments continue on the market worker.
The new score uses observed prices and verified settlements. Virtual returns do not
count as account performance. No new configuration keys or journal fields are required.

## Adaptive trading and continuous research in 4.0.0

**Decisions → Historical research** explains the top candidate's adjustments. Open
**Estimated fills** in the same table for buy and sell estimates at the planned quantity.
The scanner applies research only to live candidates. Orders still require execution
permission, fresh prices, available capital and every existing ownership and risk check.
Members-first sorting and F2P fallback stay in effect.

- A matching public item profile needs at least 12 observations over at least 11 minutes,
  with mean spacing at most 30 minutes. The last sample must be under 15 minutes old.
  Both live sides must be at most five minutes old and at least as recent as the sampled
  sides. Mismatched names, markets, future timestamps or five-minute-only feeds
  leave the existing calculation in effect.
- Quality combines positive after-tax spread frequency (30%), historical spread support
  relative to the current spread (25%), midpoint stability (25%) and historical flow
  relative to current flow (20%). Support and flow saturate at 100%. Stability decreases
  to zero at 3% volatility. Evidence weight increases up to 48 observations and decays
  linearly to zero at 15 minutes. Weak or falling live evidence suppresses positive scores.
- Automatic market settings adjust the ranking score by up to ±20% and scale existing
  inward bid and ask offsets by up to ±25%. A zero offset stays zero. Existing margin,
  ROI, rebid, eligibility and loss restrictions remain in force. Bank sale pricing is unchanged.
- Automatic timing blends the current-to-historical flow ratio into the duration estimate
  within 0.85–1.30. Estimated GP/hour uses the same adjustment. The cycle also includes
  overhead and the separate settled-order correction. Fill estimates never trigger logout.
- Automatic capital can reduce the existing item ceiling by up to 35%. Research cannot
  increase the account budget, concentration limits or buy limits. Multi-slot allocation
  keeps the same research inputs after resizing quantities. Manual market, timing and
  capital overrides each disable their respective adjustment.
- Both virtual experiments run on healthy public feed updates. The account experiment
  uses the last verified membership eligibility during logout. Start, stop and resume
  persist immediately. Running portfolios resume after the same account loads. An
  account switch detaches the old portfolio and requires a plugin restart. No simulated
  balance, order, fill or profit enters the live journal or the live score.

## Automatic public research

Start the plugin and open **Research → Automatic research** to see progress.
[Read the illustrated walkthrough](docs/KSP_Standalone_GE_Flipper_Guide.md#use-research-in-470).

- **Discovery** runs on the existing public market worker in scan and execution modes,
  even with the dashboard closed. A successful hourly-backed feed refresh supplies up
  to 128 distinct samples every 60 seconds. No extra HTTP calls or real orders are made.
  Both price timestamps must advance and be at most five minutes old. The sample requires
  a positive buy limit, liquidity and a high price above the low.
- Up to 64 places favor positive after-tax spreads multiplied by the smaller of limit
  and flow, weighted by 1 + market confidence / 100. Remaining places rotate by ID.
  Public coverage includes F2P and members items regardless of account eligibility.
  Live risk, membership priority and trading rules are unchanged.
- **Profiles** track average after-tax spread, frequency of positive spreads, mean
  slower-side flow and sample standard deviation of log midpoint returns. Intervals
  vary between observations. These statistics describe the retained sample.
- The public benchmark uses an independent 100 million GP Balanced wallet per item. The existing
  simulator applies tax, volume participation, buy limits and delayed fills. Its net
  excludes unsold stock. Account settlements and fill evidence come from the journal
  and remain separate. The hourly comparison below the Research tab uses separate virtual wallets.
- Profiles and the rotation cursor persist under
  `~/.runelite/ksp/standalone-flipper/market-v1/auto-v1`, shared locally between clients.
  A file lock serializes updates. There are at most 2,048 profiles. Each pass removes
  profiles idle for 30 days and then the least recently sampled overflow. Active
  aggregates can span more than 30 days. The cumulative observation count includes
  evicted samples. The hourly price archive retains its independent 30-day window.
- On the next healthy refresh the worker validates the gzip checksum, schema, timestamps
  and wallet accounting. It falls back to the previous snapshot on failure. If both
  copies fail, sampling pauses and preserves the files. A temporary file is discarded
  on the next locked update. Each snapshot is limited to 4 MiB uncompressed.

## Receipt recovery in 3.7.0

A failed inspection defers only the checked transaction and revision on its current world
for 60 seconds. A ready managed collection can interrupt a bank inspection. An unrelated
offer in the old slot stays untouched. A matching item anywhere blocks delayed settlement.

For simultaneous positive buy refunds the worker requires terminal purchase records,
a common inventory GP baseline, exact per-item inventory and the full combined GP change
in two samples 750 ms to 4 seconds apart. Each journal write advances the remaining
baselines by just the confirmed order's refund. A restart can resume with the next order.
Mixed sale credits, incomplete totals and ambiguous stock stay pending.

The dashboard queues one latest transaction snapshot and reuses unchanged rows.
Closed history remains available for reporting and export.

## Persistent experiments and exposure controls in 3.7.0

- Each account has one paper portfolio. All three profiles receive the same starting GP
  for comparison. Each splits it among the selected items in input order, assigning any
  remainder one GP at a time. Cash never moves between items. Per-profile drawdown
  uses the combined realized balance after each timestamp. Missing quotes leave cash idle.
- Virtual wallets, pending bids, fees, open units, buy limits and both quote timestamps
  survive restarts. On resume both price timestamps must advance. Clock time includes
  offline gaps, with no synthetic fills during the gap. The saved running or stopped state survives reload.
- The account's .paper, .capital and .caps files use independent atomic replacements,
  checksums and account checks. They never enter journal replay. Invalid caps pause new
  bids and funding until replaced. Invalid capital history is preserved and new observations
  stay in memory. A new experiment replaces any previous paper snapshot.
- Item and category caps are optional percentages of the smaller of managed capital and
  effective budget. They constrain new bids before final profitability checks, including
  rebids. Existing reservations in the same category count against the ceiling.
  Both caps default to off. Existing settings, loss limits and members preference still apply.
- Research counts verified zero-fill cancellations and reconciled positive buys. It reports
  historical any-fill and full-fill rates after five bids. The Wilson interval is descriptive.
  First-fill median and nearest-rank p90 use the latest 128 valid observations and require three. Execution delay,
  market changes and unresolved bids can bias this sample.
- The report worker caches chart ranges and up to 1,538 extrema-preserving indices per
  line. Tab repaints reuse those indices. Settlement totals retain full precision.

## Research and portfolio controls (M6–M10, v4.7.0)

See the [Research walkthrough](docs/KSP_Standalone_GE_Flipper_Guide.md#use-research-in-470).
The 32 existing config keys are unchanged. The optional profile field in a trade is absent
in older journals. Analysis runs on demand outside the game thread.

- **M6** stores one compressed public sample per UTC hour under
  `~/.runelite/ksp/standalone-flipper/market-v1`. The rolling 30-day reader checks gzip
  integrity, timestamps, duplicate IDs and positive flow. Only two-sided prices up to
  300 seconds old from non-degraded snapshots qualify. Gaps stay empty. Three observations
  are required to compare a midpoint with the prior mean. Absolute moves of 15% flag
  anomalies. No archive value can authorize a live offer. Cycle forecasts and hourly scores
  incorporate the item’s actual / predicted duration ratio after three matched settlements.
  The median of the last 32 matched ratios is clamped to 0.5–2 and weighted by n/(n+10).
  This sample excludes recovered trades, bank sales and missing purchase settlement times. Collection estimates include
  time spent waiting for collection and require three timed buys.
- **M7** estimates categories by item name and computes effective positions as the reciprocal
  of summed squared reservation shares. Pairwise return correlation requires 12 aligned
  consecutive-hour changes and nonzero variance. Values at least 0.8 flag concentration.
  The optional daily net loss limit uses UTC settlements and an atomic checksummed account
  `.risk` file. Keep this with the journal. Invalid settings pause new buys and funding.
- **M8** separates verified profits from held inventory marks. The report charts UTC activity,
  drawdown and prediction errors. Up to 1,440 account balance samples persist across restarts,
  usually one per minute. Verified bank changes may add samples. Missing bank GP stays unknown.
- **M9** adds read-only journal inspection, review previews, endpoint and refresh counters,
  script tick timing, script-thread CPU time where supported and JVM-wide heap usage.
  Validation checks both dependency digests, the Java 11 target, API signatures and
  interruption after each of the mirror, receipt and primary writes.
- **M10** replays up to eight items per virtual profile with equal starting allocations. The profiles allocate up to
  30/40/50 percent of cash and move inward by 0/10/20 percent of after-tax spread room.
  Each side uses up to 5 percent of observed slower-side flow scaled by elapsed time,
  capped at one hour. The virtual four-hour purchase limit begins at first fill.
  Buys require a later low at or below bid. Unfilled bids refresh on the next sample.
  Sales require a later high reaching the ask, with a modeled low-price exit after four
  hours. The simulation uses the plugin tax function, excludes unsold stock from realized
  results and has no access to the order dispatcher. These are simplified comparisons
  without full live selection, queue priority or dynamic reallocation.

## Journal verification

Keep the entire account directory together. Legacy journals remain readable and gain
a current mirror and commit receipt on the next save. Under the account lock the writer
preserves the prior primary in .bak, writes .mirror, commits its account, count and
checksum in .head and replaces the primary. Startup can rebuild either damaged copy
from the other when it matches the receipt. Before replacing a damaged primary,
startup replays the mirror, validates open positions and pending transfers, and keeps
a .damaged-* copy. A stale .bak cannot authorize trading. Missing or invalid receipts
for mirrored journals require investigation. Checksums guard against accidental damage.
Keep independent backups for disk loss.

## Validation and parity

Run from this directory with Python 3.9+, a JDK 21 and both original dependencies outside the repository.

```sh
python3 tools/validate.py --microbot ../../microbot-2.6.74.jar --loader ../../KSP_Source_Loader-v2.3.3.jar --out ../../dist
```

The runner pins both dependencies by SHA-256, uses javac --release 11 by default
(or pass --ecj /path/to/ecj.jar for ECJ -11), checks every plugin class and runs
all suites against the packaged JAR. The KSP Debug probe runs separately with the
sibling kspsupport sources. The output includes a plugin-only JAR and a ZIP with
source, documentation, a JAR checksum and a test report. Neither dependency ships
in the bundle. Regenerate the three synthetic previews by running DashboardPreviewTest
with assertions enabled and -Dpreview.dir=docs/images.

For hosted builds, set KSP_MICROBOT_URL and KSP_SOURCE_LOADER_URL as Actions secrets
with read-only HTTPS downloads. Set the repository variable KSP_FLIPPER_CI to true
to build on relevant pushes to dev. Manual dispatch also requires the dev ref.
Pull requests never receive dependency URLs through this workflow.

Local validation used ECJ -11 on Java 21 against Microbot 2.6.74 and Source Loader 2.3.3.
The 133 assertion suites cover API linkage and Java 11 class files, journal recovery, accounting,
market filters, simulated API failures and session decisions. Live GE widgets, bank timing,
profile return and hot unload require in-client validation. Version 4.7.0 is a development build
on dev pending that validation. No stable binary has been published.

### Compatibility and parity audit

The comparison uses the sibling [geflipper](../geflipper) sources at the PR #534 baseline,
including FlipperConfig, FlipperScript, FlipperSessionStats and FlipperWaiting.

| Area | Existing flipper | Standalone 4.7.0 |
|---|---|---|
| Configuration and input | Guide, action delays, highlight retry, price and quantity shortcuts | All 32 standalone keys retained. Uses direct GE requests. Highlight-specific settings and keyboard shortcuts are incompatible and excluded. |
| Recommendations | Follows external highlights | Independent Wiki analysis. No external overlay reader, account service or Flipping CoPilot dependency. |
| Offer lifecycle | Resolves highlighted widgets | Multiple verified slots, individual collection, recovery, cancellation and bounded replacements. Unrelated offers are excluded. |
| Travel and bank | Auto-walk, inventory preparation and withdrawals | GE routing, bounded interaction retries, inventory checks, verified bank receipts, one-at-a-time confirmed stock sales and optional capped coin funding. |
| Profit and history | Session FIFO gross on observed activity including manual offers | Actual verified GP receipts on fully settled managed trades, account journal, period comparisons, item statistics and CSV. Manual offers are excluded. |
| Overlay and diagnostics | Optional session overlay, action and prompt logs | Compact capital, trade and market sections. No standalone master overlay toggle. Transition logs and optional KSP Debug operational fields. |
| Waiting and login | Watches pending offers, timed return and title reminder | Market-aware wait across all owned slots, countdown in overlay, same-profile and world return. No title rewrite or automatic login after restart. |

The scanner publishes immutable ranked snapshots. Swing updates run on the event thread and
queued updates expire when the window closes. Client inventory and offers are read together
on the client thread. KSP Debug reads status, transactionState and marketState through
[the existing monitor](../kspsupport/KspRuntimeDebugMonitor.java). It needs no production
import. To run the optional integration probe after the commands above, compile the sibling
support sources and run the probe against the same classpath.

```sh
javac --release 11 -proc:none -cp "$out:$cp" -d "$out" ../kspsupport/*.java
java -ea -cp "$out:$cp" net.runelite.client.plugins.microbot.kspstandaloneflipper.DebugProbe
```

## Changelog and Discord release notes

**KSP Standalone GE Flipper 3.0.0 • dev (includes 2.9.0)**

- Verify account journals and repair matching copies at startup. See Decisions for status.
- Reuse settlement rankings and period summaries, bound chart painting and condense the overlay.
- Exercise three and eight slots across disconnects, simulate seven days of price updates
  and check exact chart totals for 25,000 settlements.
- Check API signatures, all 37 settings and packaged classes before distributing builds.

**KSP Standalone GE Flipper 2.8.0 • dev (includes 2.7.0)**

- Approach the GE, verify bank and clerk interactions and protect unrelated items and offers.
- Resume verified banked trades and optionally sell selected existing stock with separate accounting.
- Add calendar and rolling statistics, item cohorts, leg durations, utilization, recovery counts and CSV reports.

**KSP Standalone GE Flipper 2.6.1 • dev (includes 2.6.0)**

- Score results in settlement order and show profit and duration accuracy by item.
- Scale new exposure with realized drawdown, market evidence and forecast misses.
- Restore the automatic loss pause from the existing journal without blocking recovery.

**KSP Standalone GE Flipper 2.5.1 • dev (includes 2.5.0)**

- Show price history, spread stability, confidence, item flow thresholds and estimated duration.
- Compare entry forecasts to settlements and show how long capital has been committed.
- Adapt stale checks to partial fills and competing bids. Verify prices before retrying.

**KSP Standalone GE Flipper 2.4.3 • dev (includes 2.4.2)**

- Restore matching managed offers, including partial fills, from repeated verified readings.
- Reconcile verified bank receipts, reserve banked stock and check returned inventory.
- Recheck opt-in funding with bounded retries and separate confirmed transfers from profits.
- Limit concentration in multi-slot allocations and keep unresolved bids reserved.

**KSP Standalone GE Flipper 2.4.1 • dev**

- Automatically inspect simultaneous zero-fill reviews and consume verified refunds once.
- Show stock and GP conflicts in recovery logs and recheck opt-in funding after resolution.
- Prefer eligible members items on members worlds when enabled, with F2P fallback.

**KSP Standalone GE Flipper 2.4.0 • dev**

- Compare current cash, committed exposure and available budget with cumulative completed trades.
- Track unresolved exposure and lifetime archived spend separately.
- Compare weighted and mean ROI and follow realized capital growth.
- Existing journal records, CSV fields and all 32 settings remain compatible.

**KSP Standalone GE Flipper 2.3.9 • dev**

- Reopen the GE after a scheduled return, including when every managed offer is unchanged.
- Verify managed slots before restarting the online wait and prioritize pending collections.
- Display a live countdown to the next logout check and explain blocked returns.

**KSP Standalone GE Flipper 2.3.8 • dev**

- Automatically check eligible missing purchases against journal, bank, inventory and GP evidence.
- Keep uncertain exposure reserved while unrelated offers continue.
- Queue separate dashboard requests and recheck each confirmed archive.

**KSP Standalone GE Flipper 2.3.7 • dev**

- Inspect purchased reviews independently from Managed slots or Transactions.
- Check retained journal evidence and fresh bank stock before manual confirmation.
- Show the released exposure and remaining committed GP without estimating settlement.

**KSP Standalone GE Flipper 2.3.6 • dev**

- Reconcile pending collections independently, including older reviews after disconnects.
- Persist GP evidence across journal compaction and count pending reviews in Managed slots.
- Require fresh stock and balance checks before resuming a recovered position.

**KSP Standalone GE Flipper 2.3.5 • dev**

- Check automatic Smart Logout earlier and identify which offer blocks a wait.
- Keep scheduled return deadlines and report unexpected disconnects or possible inactivity.
- Respect active login attempts, user input, authentication screens and profile restrictions.

**KSP Standalone GE Flipper 2.3.4 • dev**

- Retry delayed hourly publications and bound the grace interval.
- Add a verified five-minute fallback with stricter entry checks and automatic recovery.

**KSP Standalone GE Flipper 2.3.3 • dev**

- Fix capital growth ordering, cancelled buy estimates and multi-slot runtime recovery.
- Reuse settlement charts, sort nullable numeric fields and discard stale window updates.
- Exercise dashboard rendering with the RuneLite look and feel bundled in Microbot.

**KSP Standalone GE Flipper 2.3.2 • dev**

- Show realized profits, session GP/hour, win rate and separate estimates across the dashboard.
- Add settlement charts, per-position profit estimates and formatted numeric tables.

**KSP Standalone GE Flipper 2.3.1 • dev**

- Show Smart Logout reason, remaining time and return status in the client title.
- Keep the existing session deadlines, 32 settings and journal format.

**KSP Standalone GE Flipper 2.3.0 • dev**

- Add automatic capital, market and timing settings with three profiles and independent manual overrides.
- Explain risk limits, pricing, performance feedback and per-offer timing in Decisions.

**KSP Standalone GE Flipper 2.2.2 • dev**
- Persist verified GP movements with the account journal and reconcile delayed receipts.
- Isolate verified stock reviews and report recovery details in Managed slots.
- Improve allocation on tight budgets and prioritize coin-only collections that fit.

**KSP Standalone GE Flipper 2.2.1 • dev**
- Prioritize collections, rotate same-priority work and defer blocked sales and stale actions.
- Reserve space for held stock and redistribute GP left over from capped allocations.
- Isolate verified refunds from other slots and restore unsent sales before dispatch.

**KSP Standalone GE Flipper 2.2.0 • dev**
- Use available F2P and members slots with independent recovery and serialized settlement.
- Allocate a shared budget across distinct items and display positions in Managed slots.
- Check every managed offer before smart logout and use the earliest return deadline.
- Preserve all 27 settings and the existing journal format.

**KSP Standalone GE Flipper 2.1.4 • dev**
- Compare fresh replacement bids after confirmed refunds and limit retries per side.
- Check collection slot identity and settle from observed inventory and GP changes.
- Include realized GP/hour in opportunity ranking and show active prices and retries.
- Keep the 27 existing configuration keys and legacy recovery workflow.

**KSP Standalone GE Flipper 2.1.3 • dev**
- Confirm legacy zero-fill refunds in Transactions and verify GP, GE and bank before resuming.
- Show archive rejection reasons and retain the original REVIEW and cooldown.
- Test against a reconstructed Steel platebody snapshot serialized by v2.0.1 (2dccd389).

**KSP Standalone GE Flipper 2.1.2 • dev**
- Recover verified empty buys from REVIEW and show verification or conflict details.
- Keep the original review through compaction and apply a restart-safe item cooldown.
- Retain all 27 settings. Live client verification remains pending.

**KSP Standalone GE Flipper 2.1.1 • dev**
- Count verified partial buys after final sale and reject inconsistent fill costs and receipts.
- Compact superseded snapshots and isolate restarted workers from interrupted ticks.
- Recover delayed bank balances, validate settings and refresh dashboard results at settlement.
- Skip malformed mapping rows and retry unusable market data without caching a failed refresh.
- All 27 keys retained. Live client verification remains pending.

**KSP Standalone GE Flipper 2.0.8–2.1.0 • dev**
- Smart logout plans around expected fills and stale checks before departure. Quote expiry during a break preserves the countdown.
- Resume session totals and saved runtime when recovering an unfinished order after login.
- Open the dashboard for period results, the top 25 opportunities, item results and transaction CSV.
- Updated the overlay and KSP Debug fields. All 27 configuration keys carry over.
- Live client verification remains pending.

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

For other manually resolved REVIEW trades, switch to scan mode, open
the bank, select the history row and use **Archive reviewed trade**. The account must have no
matching GE offers or matching stock in the bank or inventory. This preserves the record and
excludes it from profit. Legacy snapshots still require separate manual review.

### Item-specific review in 3.0.1

Leave unrelated offers in place, even if they reuse the old slot. The plugin checks
every slot for the reviewed item and checks its inventory and bank stock separately.
A matching offer anywhere prevents an absence-based release. An unchanged managed
bid can stay open during a verified refund. A changing debit, competing receipt,
ambiguous sum or GP mismatch keeps the reservation pending. Check Managed slots
before intervening. Avoid moving GP during verification.
