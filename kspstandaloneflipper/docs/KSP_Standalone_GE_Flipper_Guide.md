# KSP Standalone GE Flipper — How to Use

## Client session statistics (v4.7.9)

Session runtime follows the current client process rather than the plugin instance. Plugin reloads do not reset the process clock. Completed transactions are attributed to the current process when settled.

Restarting the client starts a new session while retaining historical journals, lifetime profit and Members/F2P statistics. The dashboard displays separate current-session profit, lifetime realized profit and capital growth charts.

Legacy transactions without explicit process identifiers use timestamp-based attribution. Live restart and account-switch qualification remain outstanding.

## Native Microbot sidebar (v4.7.9)

Successful same-account transaction checks preserve dashboard visibility. Missing or mismatched account data invalidates financial presentation until the main worker verifies the account again. Unverified activity text displays client-data diagnostics instead of previous transaction details.

Select the KSP Standalone GE Flipper icon in the Microbot sidebar to inspect runtime, inventory GP, available trading capital, committed capital, realized profit, managed offers and recovery holdings.

The compact in-game overlay displays runtime, session profit, profit per hour, GE slot availability, recovery holdings and current status.

Select **Open Advanced Dashboard** to reopen the detailed dashboard without modifying the saved Show History preference.

When client information is unavailable, inventory GP and GE slot availability are displayed as unavailable rather than being interpreted as empty. The runtime status identifies missing player information, inventory containers, incomplete GE offer arrays or unavailable individual GE slots.

Account-specific balances, profits and positions are hidden until verified. The advanced dashboard waits for verified account data before opening. Temporary snapshot failures suspend account-specific presentation without resetting an explicit dashboard dismissal. Pending requests remain queued until account presentation is authorized. Existing session and lifetime profit visibility settings also apply to the sidebar.

Missing client information does not authorize new transactions. Existing journal and transaction safeguards remain in effect.

The sidebar refresh timer is stopped and its navigation entry removed during plugin shutdown and hot unload.

The reported sessionstest client variant still requires live compatibility verification.


A practical guide to setting up, running and monitoring the standalone Grand Exchange flipper in Microbot. No Flipping CoPilot plugin is required.

The screenshots illustrate the interface; their prices, profits and saved settings are examples, not required values or guaranteed results.

**Automatic bank funding (4.7.4):** Automatic bank funding waits for initial verified market risk evidence even when optional adaptive market restrictions are disabled. This preserves the existing funding prerequisite without enabling adaptive restrictions for inventory-only trading or changing manual capital controls.

**Startup market risk (4.7.3):** When adaptive market risk and automatic capital are enabled, the initial capital ceiling remains restricted until verified risk evidence becomes available. The Decisions diagnostics report pending evidence rather than an unrestricted market. Existing persisted restrictions are restored through market refresh; startup does not advance recovery counters. Existing positions and user settings are preserved.

**Validation isolation (4.7.2):** Development regression tests use temporary JVM homes and console-only logging. Synthetic validation output is separate from live client diagnostics and must not be interpreted as actual trading activity.

## Contents

- [1. Before you start](#1-before-you-start)
- [2. Configure the plugin](#2-configure-the-plugin)
- [3. Start your first session](#3-start-your-first-session)
- [4. Read the overlay](#4-read-the-overlay)
- [5. Use the dashboard](#5-use-the-dashboard)
- [6. Customize your settings](#6-customize-your-settings)
- [7. Stop and resume safely](#7-stop-and-resume-safely)
- [8. Troubleshooting](#8-troubleshooting)

## 1. Before you start

1. Load KSP Standalone GE Flipper in Microbot.
2. Log into the account you intend to use. Start near the Varrock GE or allow the plugin to walk there when you enable **Execute offers**. Scan mode stays in place. If travel is blocked, move to the GE yourself.
3. Put the GP you want available for trading in your inventory.
4. Leave at least two inventory spaces empty.
5. Disable other GE trading plugins. Do not run multiple instances on the same account.
6. Check your existing GE offers. Manual offers occupy slots and are not managed by the Flipper.

F2P accounts have three GE slots; members accounts have eight. The plugin may leave slots empty when there is insufficient capital or no suitable opportunity.

## 2. Configure the plugin

Open the plugin settings in Microbot. Start with the following settings rather than copying all the values in the screenshots.

![General and advanced settings](images/configuration.png)

| Setting | Recommended first session |
| --- | --- |
| Automatic configuration | On |
| Risk profile | Balanced |
| Allow members items | Off for F2P; optional for members |
| Excluded item IDs | Empty unless you need exclusions |
| Execute offers | Off initially |
| Use manual capital settings | Off, or On to enforce a specific budget |
| Use manual market settings | Off |
| Use manual timing | Off |
| Fund from bank | Off |
| Cancel stale offers | Off initially |
| Reprice stale offers | Off initially |
| Smart logout | Off initially |
| Maximum loss per trade (GP) | 0 |
| Open dashboard and history | On |
| Show session results | On |
| Show lifetime results | On |

**Important:** Automatic configuration derives trading capital from inventory GP and managed exposure. The saved manual budget is not a hard cap in automatic mode. To enforce a specific limit, enable **Use manual capital settings** and enter your budget, reserve, item cap and maximum quantity.

Keep optional session actions disabled until you understand the normal trade lifecycle. They can be enabled individually later.

## 3. Start your first session

### Step 1 — Scan before trading

Enable the plugin while **Execute offers** is off. Open the dashboard and select **Opportunities**. Wait for usable market data and inspect the proposed buy prices, sell prices, quantities and estimated profits.

If the list is empty, check **Decisions** for the effective budget and rejection reasons. Do not assume an empty list means the plugin is broken.

### Step 2 — Enable trading

When satisfied with the settings, enable **Execute offers**. The plugin can now place offers in available slots. Keep the account near the GE, leave inventory space available and avoid changing coins, stock or offers manually while it runs.

### Step 3 — Follow a trade

A typical trade progresses through these stages:

1. The scanner selects an eligible item and allocates GP.
2. A buy offer is submitted and monitored.
3. Confirmed purchased items and any applicable refund are collected.
4. Purchased stock is offered for sale.
5. Sale proceeds are collected and verified.
6. The completed trade appears in the realized profit statistics.

Partial fills, cancellations and recovery may add intermediate stages. A sale can use a different slot from its original buy. Do not place a replacement offer yourself merely because a slot appears empty.

### Step 4 — Monitor the first completed trade

Open **Managed slots** to follow active offers and **Transactions** to inspect completed trades. Use **Performance** to check realized net GP. Estimated open profit is not money already earned.

## 4. Read the overlay

![In-game overlay](images/overlay.webp)

The overlay is the quickest way to see what the plugin is doing. The overlay shows up to four positions. Open **Managed slots** for the full list. Performance and Decisions show the v3.5.0 dashboard with simulated data. The other screenshots show earlier versions. In v3.5.0, scroll horizontally in wide tables to see the new columns.

| Field | How to use it |
| --- | --- |
| Time running / Mode | Confirm runtime and whether the plugin is executing offers or scanning. |
| Session | Read the current action, waiting reason or recovery status. |
| Free spaces / GE stacks | Check inventory capacity for collections. |
| Occupied / free | See whether any GE slots remain available. |
| Owned offers | Distinguish managed offers from other occupied slots. |
| Inventory | Check the actual coins in your inventory. |
| Available to trade / Committed | Check what you can allocate next and what is already reserved. |
| Total managed / Committed in review | Check the managed balance and any reservation awaiting review. |
| Flips / weighted ROI | Compare lifetime realized profit with total purchases on completed flips. |
| Bank coins / Recovery | Check bank visibility and transaction reconciliation. |
| Managed transactions | Follow item, phase, fills, prices and exposure. |
| Market | Check quote freshness and eligible item counts. |
| Session / lifetime results | Review completed trade results when enabled. |

For example, **Waiting for BUYING Feather** means a buy offer is being monitored, not that the plugin must immediately submit another order. If occupied/free is 3/0 on F2P, waiting can be entirely normal.

## 5. Use the dashboard

Enable **Open dashboard and history** in Statistics to open the dashboard. Closing its window does not stop trading; toggle the setting off and on to reopen it.

### Performance — check actual results

![Performance dashboard](images/performance-v3.png)

**1. Check what you can spend.** Read the six figures above the period table.

| Field | How to use it |
| --- | --- |
| Inventory GP | Compare this with the coin stack in your inventory. Bank coins are separate. |
| Committed GP | Check the amount reserved for open transactions, including reviews. Open bids reserve their full limit. Held and selling positions reserve remaining cost after collected proceeds, floored at zero. |
| Available trading GP | Use this for your next purchase. It is the smaller of inventory after reserve and budget after risk exposure, floored at zero. Slot and item limits still apply. |
| Total managed GP | Add inventory to managed exposure. Pending buy submissions, zero-fill reviews and isolated reviews are excluded. Missing partial bids contribute at most the verified purchase cost. This is a cost-based figure, not a market valuation. |
| Unresolved GP | Open **Managed slots** to inspect REVIEW entries. This amount is already included in committed GP. |
| Archived spend GP | Filter **Transactions** for ARCHIVED to inspect lifetime purchase costs removed from active tracking. Archiving alone establishes neither profit nor loss. |

**2. Compare completed flips.** Choose Session, 24 hours, 7 days, 30 days or Lifetime. Scroll down for the UTC day, week starting Monday and month, plus lifetime Members and F2P item results. Unknown covers trades with no item membership record. Each row covers its own period. The periods overlap, so use one row at a time.

**Purchases GP** (formerly Cost GP) adds up purchase costs across completed flips. **Proceeds GP** adds up collected sale proceeds for those same flips. Subtract purchases from proceeds to check **Realized GP**. For example, spending 100,000 GP twice after selling the first batch shows 200,000 GP in purchases. If the two sales returned 204,000 GP, realized profit is 4,000 GP and weighted ROI is 4,000 ÷ 200,000 × 100 = 2%. Mean ROI gives each flip equal weight. Weighted ROI is blank without purchase cost.

Scroll right for average buy and sell times in seconds, best and worst items by total net, recovery counts and forecast comparisons. Blank durations mean no recorded timing. **Recovered** counts managed trades that left REVIEW, while **In review** shows unresolved managed trades in the period. Compare **Forecast GP** with **Matched GP** for the same completed flips. Use **Export statistics CSV** to save this table.

**Utilization** measures the share of managed capital currently tied up. For example, 75,000 GP of managed exposure and 225,000 GP in inventory give 75,000 ÷ 300,000 = 25%.

**3. Read the charts.** Cumulative realized profit adds settled gains and losses in settlement order. **Realized capital growth** starts with the first recorded opening trading balance and adds realized results from that settlement onward. Deposits, withdrawals and open estimates do not change this chart.

**4. Check the summary cards.**

- **Session profit / Lifetime profit:** net results from completed transactions.
- **Realized GP/hour:** completed net profit divided by recorded session runtime.
- **Session win rate:** profitable flips divided by completed flips, including break-even trades in the denominator.
- **Estimated open profit:** projected results of eligible open positions; not realized profit.

For example, 15,365 GP realized and 61,276 GP estimated does not mean 76,641 GP has already been earned. The estimate can change before settlement.

### Managed slots — follow current offers

![Managed slots](images/managed-slots.webp)

Select this tab to see each active position, requested/bought/sold quantities, buy and sell prices, committed GP, estimated profit and any review reason. Check pending collections before concluding that a position is stuck.

### Bank stock — resume a trade or sell existing items

1. Enable the dashboard and **Execute offers**. At the GE, leave two free inventory spaces. Close the bank for a tick and reopen it to obtain a fresh reading. **Fund from bank** is only for GP.
2. Open **Bank stock**. A managed receipt uses the exact verified amount. Unrelated existing items can appear when only verified recovery holds remain. To start with existing stock, open the bank in scan mode before enabling execution. Check for an eligible quote, a free GE slot and no matching inventory stack or existing offer.
3. For several non-stackable units, select **Note** in the bank. Choose one row and click **Withdraw and sell selected stock**. Enter the quantity if prompted. Check the item, quantity and price before confirming.
4. Keep the bank open until the withdrawal is verified. If interrupted, reopen it and inspect **Managed slots** before trying again. The plugin checks both inventory and bank quantities and never repeats an uncertain withdrawal on its own.
5. Follow the sale in **Transactions**. An existing item has no known purchase cost, so its collected proceeds appear under **Bank sale GP**. Its sale price stays fixed. A verified collection archives that sale. A managed receipt keeps the original trade accounting. Normal flipping can resume afterward.

### Decisions — understand why the plugin is waiting

![Decisions](images/decisions-v3.png)

### Check journal health after a restart

Open **Decisions** and find **Journal integrity**. The record count includes historical
observations, so it can exceed the number of trades.

- **New journal** or **Legacy** means the account has no mirrored save yet. If history
  unexpectedly looks empty, stop and check the account and client directory.
- **Verified** means the saved account and checksum matched the commit receipt.
- **Restored verified mirror** means the primary was repaired. Check **Managed slots**
  against the exchange before changing offers. Recovery alone never proves a sale.
- **Blocked** or a journal error on the overlay means trading stopped. Close the plugin
  in every client, copy the entire `~/.runelite/ksp/standalone-flipper/` folder to a
  safe location, and retain the log. On Windows start at `%USERPROFILE%\.runelite\ksp\standalone-flipper`.
  Preserve the primary, `.mirror`, `.head`, `.bak` and any `.damaged-*` files.
  Never rename an old backup over the primary. If a single-client restart still fails,
  keep trading paused and report the error privately.


Check this tab when a purchase is not being made or the effective settings differ from saved values. It shows the current capital allocation, reserve, item cap, pricing logic, market filters, timing thresholds, scan rejection counts and top candidate.

Automatic configuration can adjust these values; the effective values shown here are more relevant than inactive manual fields.

Find your item and compare **min exposed** with **min stale**. Exposure starts when the trade is created. The stale check measures time since progress on the current offer. Partial fills can give an offer more time. **Extended** flags capital tied up for at least three base intervals. A higher-return alternative can shorten the automatic wait for an unfilled bid. Cancellation and repricing still require their own switches.

If available GP falls while inventory GP stays the same, check **Realized drawdown** and **Exposure limit**. For example, a fall from a realized peak of 500,000 GP to 480,000 GP is 20,000 ÷ 500,000 = 4%. Balanced then uses 75% of its normal budget and item cap. At 8% it uses half. Conservative uses 2% and 4%, Aggressive uses 6% and 12%. The overlay shows the current drop with lifetime statistics.

After three losses in a row across any items, automatic capital management pauses new buys and fresh bank funding for 30 minutes. Check the remaining seconds in **Decisions**. Leave the plugin running to manage existing offers. Restarting keeps the timer. Another consecutive loss restarts it. Manual capital settings bypass these portfolio controls.

### Check portfolio allocation in 4.1.0

1. Open **Decisions** and find **Portfolio exposure**. This includes unresolved
   reservations and the cost of unsold units. If a sale has already recovered the
   original cost but 3,000 GP of stock remains, that stock still uses 3,000 GP of
   your risk budget.
2. Check **Portfolio weights** for the leading candidate. A value of ×1.00 is neutral.
   **Return** rewards consistent settled results and discounts losses. **Liquidity**
   limits the size of orders that may take longer to fill. **Diversification** reduces
   exposure to items whose prices have moved together.
3. Check **Last scan** for planned slots and unallocated GP. With only one entry slot,
   the rows are alternatives. When more slots are free the planner shares available GP
   across several orders. It checks the plan again after each submission.
4. To restrict a category, use **Research → Category % → Apply caps**. For example,
   a 40% rune limit on 100,000 GP leaves 15,000 GP for all new rune bids combined
   if existing rune positions already use 25,000 GP.
5. Turn on manual capital settings if you want to disable automatic portfolio weighting.
   Hard caps and reservations still apply. The plugin can leave GP idle if a whole
   profitable order will not fit.

Correlation needs at least 12 matched hourly changes. On a new installation the
diversification multiplier can stay neutral until the archive has sufficient data.

### Opportunities — inspect potential trades

![Opportunities](images/opportunities.png)

This read-only table lists up to 25 eligible candidates ranked by estimated GP/hour and portfolio weights with members priority when enabled on a members world. Compare proposed buy and sell prices, quantity, net GP, flow floor, remaining locally tracked buy limit and trend. Sorting the displayed columns does not change the plugin's selection order. Estimates are not guarantees of price, volume or completion time.

Compare **Est. minutes** for the full buy and sell cycle. Check **5m samples** before relying on **History trend** or **Stability %**. Those need three completed intervals after startup. Stability near 100% means the after-tax spread stayed similar across samples. **Confidence** summarizes data quality and market risk. A score of 80 does not mean an 80% chance of profit.

### Transactions — inspect and export trade history

![Transactions](images/transactions.png)

Type a filter and press Enter to find records. Sort columns to inspect fills, cost, received GP and net results. Use **Export visible CSV** to save the filtered rows in their current sort and column order. Pick a new filename. The export includes timestamps, membership, forecasts, durations, recovery status and bank units. **Item performance** has a separate CSV export. Archive controls are for independently resolved REVIEW transactions only; see troubleshooting below.

### Item performance — compare historical results by item

![Item performance](images/item-performance.png)

Use this tab to compare completed flips, wins, losses, units sold, net GP, ROI, allocation percentage and temporary exclusion end times. Historical results may influence future allocation; they do not guarantee that an item will remain profitable.

Scroll right to **Forecasts**. Compare **Forecast GP** with **Matched net GP**, then **Forecast min** with **Actual min**. These totals use the same completed trades. A partial purchase can earn less than the original full-order estimate. Older trades without estimates appear in lifetime results only for this comparison.

Sort by **Item score** to compare recent returns, win history and missed forecasts. The score starts at 50 out of 100. A low score can reduce ranking and allocation. Check **Profit accuracy %** and **Time accuracy %** alongside the forecast totals. A 100 GP forecast followed by 70 GP earned gives 70% profit accuracy. Earning 130 GP also gives 70% accuracy, but beating the target carries no penalty. Blank accuracy means no matched forecasts.

## 6. Customize your settings

### General

| Setting | When to change it |
| --- | --- |
| Automatic configuration | Leave enabled for adaptive settings; disable to use all manual values. |
| Risk profile | Choose Conservative for stricter automatic limits, Balanced for the middle profile, or Aggressive for looser limits. |
| Allow members items | On a members world, enable this to prioritize eligible members-only items. F2P items remain available when no members item qualifies. All risk and profit filters still apply. |
| Excluded item IDs | Enter comma-separated numeric item IDs to prevent new purchases of those items. |
| Execute offers | Off for recommendations only; On to permit trading actions. |

The automatic profiles use the following base values before adjustments:

| Profile | Reserve | Item cap | Base ROI | Hourly flow per side | Quote age | Base stale time |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Conservative | 20% | 30% | 2% | 1,000 | 180 s | 20 min |
| Balanced | 10% | 40% | 1% | 500 | 300 s | 15 min |
| Aggressive | 5% | 50% | 0.5% | 250 | 450 s | 10 min |

### Advanced capital — set your spending limits

Enable **Use manual capital settings** to override automatic capital calculations while keeping automatic market and timing settings.

| Setting | Purpose |
| --- | --- |
| Total trading budget GP | Caps total committed trading GP. |
| Maximum quantity | Caps units per order. |
| GP reserve | Keeps GP outside the trading allocation. |
| Per-item capital cap GP (0 uses budget) | Limits exposure to a single item. |

Example: With 350,000 GP in inventory, a 20,000 GP reserve, a 250,000 GP manual budget and a 100,000 GP item cap, the total commitment is capped at 250,000 GP and any single item at 100,000 GP, subject to further eligibility checks. The budget does not require the plugin to spend all available GP.

### Advanced market — control candidate selection

Enable **Use manual market settings** to apply your saved filters and pricing strategy.

| Setting | Purpose |
| --- | --- |
| Minimum net GP per item | Minimum estimated after-fee margin per unit. |
| Minimum hourly volume per side | Minimum buying and selling liquidity. |
| Minimum batch profit GP | Minimum expected net result for the full order. |
| Minimum ROI in basis points | Minimum estimated return; 100 basis points equals 1%. |
| Maximum quote age in seconds | Rejects old price observations. |
| Maximum price deviation percent (0 disables) | Limits deviation between available price averages. |
| Pricing strategy | Conservative preserves more spread; Balanced and Aggressive may compete more on price. |
| Block price drops (%) | Blocks new purchases when available prices show a sufficiently large decline. |

Filters operate together. Raising one can eliminate candidates even when the others are satisfied. Market-data fallback may impose stricter limits.

### Session — optional actions

![Session settings](images/session.png)

| Setting | How it works |
| --- | --- |
| Use manual timing | Apply saved stale, online and offline minutes instead of automatic timings. |
| Fund from bank | Allows repeat top-ups between positions toward the capped budget plus reserve. A shortfall of 20% of the capped budget or coins at or below reserve triggers a recheck, with five minutes between routine bank attempts. Disable this to use inventory GP only. |
| Cancel stale offers | Permits cancellation of verified managed offers after the effective stale threshold. |
| Stale after minutes | Saved manual threshold without fill progress. |
| Reprice stale offers | Requires cancellation enabled; permits qualifying replacement bids or sales. |
| Maximum reprices per side | Limits replacements per buy or sell side (0–10). |
| Maximum loss per trade (GP) | Projected net loss limit after estimated fees; zero requires break-even or better at submission. |
| Smart logout | Optional logout while eligible managed offers are unchanged. |
| Online wait minutes | Saved manual online wait before logout eligibility. |
| Maximum offline minutes | Saved maximum rest; the actual rest can be shorter. |

Automatic configuration does not turn on any of these action switches. With automatic timing, Balanced uses a 15-minute base stale time, a two-minute online wait and a five-minute maximum rest. Check Decisions for effective per-offer timing. A loss limit is not a guarantee against losses.

### Check the Smart Logout countdown

The default maximum is five minutes. The plugin checks expected fills and upcoming offer
reviews before leaving. Check the planned seconds in the **smart wait** log line.
For a 300-second plan at 10:06:34, the scheduled return is 10:11:34. If a quote expires
at 10:06:41, the countdown should still show **04:53**. The client title and session
status use the same deadline. Look for `offline decision=keep deadline` in the log.

A recorded cancellation, terminal offer or material crash signal with fresh prices
and hourly data can still prompt an urgent return. A missing quote or revised fill
estimate alone cannot. After returning, let the plugin reopen the GE and check offers.

Smart logout requires a compatible active Microbot login profile for automatic return. Manual or unexpected logout does not trigger automatic return. If login or GE reopening cannot complete, log in or open the GE yourself as indicated by the status.

### Statistics

**Show session results** and **Show lifetime results** control the displayed statistics. **Open dashboard and history** opens the detailed window described above.

## 7. Stop and resume safely

1. Inspect Managed slots and Transactions for unfinished offers and pending collections.
2. Disable Execute offers to stop automated trading actions, or disable the plugin to stop its worker.
3. Do not assume stopping the plugin cancels existing GE offers. They may remain active.
4. Keep the account journal and its backup. Do not delete them to clear a review.
5. On the next session, use the same account and inspect recovery status before making manual changes.

The journal is stored under `~/.runelite/ksp/standalone-flipper`. Unfinished transactions are restored and reconciled; uncertain activity is not automatically repeated.

## 8. Troubleshooting

| Symptom | What to do |
| --- | --- |
| No purchases | Confirm Execute offers is enabled, then check Decisions, free slots, GP, filters and market freshness. |
| All slots occupied | Inspect Managed slots. Waiting for fills can be normal. |
| No eligible opportunities | Check exclusions, membership, buy limits, capital and effective market thresholds. |
| Market data delayed or degraded | Check the Market status. A verified fallback has stricter rules; without usable data new purchases stop. |
| Bank unavailable | If a recovery or funding check requests it, open the bank manually near the GE. |
| Dashboard closed | Toggle Open dashboard and history off and on. |
| Profit differs from estimate | Compare confirmed cost and received GP in Transactions; open profit is only projected. |
| REVIEW / isolated REVIEW | Inspect the recorded reason and actual GE, inventory and bank evidence. Do not recreate the offer or delete the journal. |

### Resolve a REVIEW transaction

A review means the plugin cannot safely confirm the transaction outcome. Some verified isolated reviews allow unrelated trades to continue; others prevent new purchases.

**Let automatic review run first.** Keep **Execute offers** enabled, stay near the GE and banker, and leave the bank closed. The plugin checks GE offers, inventory and live bank stock. Wait for the check to finish before moving coins or items. These checks do not require bank funding.

**If an offer reappears**, leave it in place. The plugin checks the original world, slot, item, side, price and fill history twice before resuming the order. Recreating the order yourself can make ownership ambiguous.

**If Managed slots shows verified bank stock**, use the Bank stock tab above or manually withdraw only the indicated quantity, close the bank and reopen it. Wait for the stock check to finish, then close the bank. The plugin checks both the inventory quantity and the remaining bank stock before resuming. If the original bank balance was unknown, the plugin cannot identify a receipt from the current balance alone.

Open **Decisions** to check confirmed bank withdrawals and reservations excluded from managed capital. Moving GP from your bank does not earn profit.

For several missing zero-fill buys, the plugin compares your inventory GP change with the recorded debits. It releases a reservation only when the refund can be identified and the stock checks pass. An empty GE or a bank balance alone cannot prove a refund. Check the recovery message and client log for the affected item, offers, stock and GP. Unresolved checks retry after about a minute.

**If you have independently confirmed a full refund with no fills**, disable **Execute offers**, close the bank for two seconds and reopen it. Go to **Transactions**, select one REVIEW row and choose **Archive reviewed trade**. For older records choose **Manual settlement**. Repeat only for independently verified rows. Close the bank and re-enable execution when ready. The plugin rechecks funding after the last blocking review if bank funding is enabled.

For an independently resolved purchased-item review:

1. Disable **Execute offers** but keep the plugin running.
2. Check GE history and actual stock. Leave the bank closed for two seconds, then open it yourself.
3. Select the affected row in **Managed slots** and click **Review selected purchase**, or use **Archive reviewed trade** in Transactions.
4. Inspect the transaction ID, fills, cost and GP evidence.
5. Confirm within two minutes only when the outcome is independently resolved, keeping the bank open. Matching stock or offers block archiving.

Archiving preserves history, releases verified exposure and does not book profit. If the outcome is unknown, leave it in REVIEW. See the [technical README](../README.md#recovery-and-accounting) for the full recovery rules, including legacy zero-fill records.

### Reporting a problem

Include the plugin version, the overlay status, relevant Managed slots and Decisions screenshots, transaction details and relevant client logs. Remove credentials and unrelated personal information before sharing.

---

[Return to the plugin README](../README.md)

### Item-specific review in 3.0.1

Leave unrelated offers in place, even if they reuse the old slot. The plugin checks
every slot for the reviewed item and checks its inventory and bank stock separately.
A matching offer anywhere prevents an absence-based release. An unchanged managed
bid can stay open during a verified refund. A changing debit, competing receipt,
ambiguous sum or GP mismatch keeps the reservation pending. Check Managed slots
before intervening. Avoid moving GP during verification.

## Check a delayed collection

1. Open **Managed slots** and find the item in REVIEW. Leave unrelated GE offers in place.
   A second offer for the same item in any slot prevents automatic confirmation.
2. Keep the collected items and GP in inventory while the plugin checks two readings.
   For example, two 1,000 GP purchases costing 990 and 980 GP return 10 + 20 = 30 GP.
   Starting from 5,000 GP after placing both bids, the expected balance is 5,030 GP.
   Both item quantities must also match. A refund adds no realized profit.
3. Check **Transactions** for each purchase. A confirmed purchase moves to HELD.
   If a balance or quantity differs, check GE history and bank stock before any manual
   action. The plugin keeps uncertain exposure reserved. Never archive solely to clear a slot.

## Use Hold & Recover

1. Enable **Execute offers**, **Cancel stale offers** and **Reprice stale offers**.
   Set **Maximum reprices per side** above zero. Existing settings stay unchanged.
2. If you see **Smart logout deferred – price drop**, check **Managed slots**.
   A stale managed sale qualifies when fresh liquid market data confirms a drop
   and the current high would fail to earn a profit on the remaining units.
   A buy, a profitable sale or a missing quote alone cannot trigger a hold.
3. Leave the GE and inventory alone during cancellation. After receipt verification,
   **Decisions** shows **Hold & Recover**, units, minimum price and committed GP.
   Other items may use the slot. Stock still counts against capital limits.
4. Keep returned units in inventory. For verified bank receipts, use **Bank stock**
   to confirm withdrawal of the exact quantity. Enable Note mode for multiple
   non-stackable units. The plugin checks both inventory and bank changes.
5. The plugin checks for a free slot and fresh profitable prices after a one-minute
   cooldown. A relist uses one replacement attempt. The price may never recover.
   Verified holds can wait through Smart Logout. Review any stock mismatch before
   proceeding.

### Check whether holds are blocking offers

Open **Decisions → New offer capacity**. Two recovery holds and an empty F2P
exchange should show three slots available. On a members world, the same
holdings leave eight slots available. Leave the exact quantities in inventory.
The plugin skips purchases of held items and waits for a spare slot before
relisting them. A manual offer still occupies its slot.

If slots are available but there are no bids, check **Available trading GP**,
**Portfolio protection** and the opportunity filters. For example, two recovery
holdings costing 600 GP each plus 450 inventory GP give 1,650 GP managed.
With a 10% reserve and no tighter limits, 450 − 165 = **285 GP** can fund new bids.
The 1,200 GP in stock remains invested. It cannot fund orders until collected as GP.

## Check why a free slot is waiting

1. Open **Decisions** and find **Capital ceiling**. With **Adaptive Market Risk** off, an observed market restriction can still appear with `applied=off`. Realized losses, reserves, committed costs and manual budgets can still limit cash.
2. Read **Primary** for the number of items checked and each first rejection. For example, `FLOW` means insufficient liquidity, `STALE_LOW` or `STALE_HIGH` means an expired quote, and `MIN_NET` means the affordable quantity earns too little after costs. The example number is an item ID.
3. If automatic market selection finds nothing, **Secondary** shows up to 64 retries when cash and slots are available and a quote qualifies. Check **Retry exclusions** and **Item risk reasons** for the breakdown. Since 4.7.1, the flow example includes `retryStatus`. `no lower secondary threshold` means the secondary liquidity floor is equal to or higher than the primary requirement, so a relaxed retry is unavailable. `eligible for review` means the liquidity retry check passed, not that an offer is guaranteed; available slots, cash and all remaining safeguards still apply. A stable item with three consecutive completed five-minute samples can qualify at half the usual volume floor with a bid capped at 1% of measured flow. These are repeat checks of the same quotes. Manual market thresholds stay in force.
4. Check recovery holdings separately. A held item such as Earth rune stays reserved against duplicate purchases and keeps its cost committed. Other items can trade while its price recovers. A free slot stays empty if no offer passes.

In **Research → Execution**, “No verified samples” means there is no matching receipt for that side, market regime, profile and target. Estimates with fewer than eight samples are informational. Use **Managed slots** for actual fills.

## Understand a smaller bid or a changed price

- Check **Decisions** for the measured flow and retry floor. In Balanced mode a stable F2P item priced at least 2,500 GP can qualify at 187 units/hour after six consecutive five-minute samples and sufficient turnover. At 200 units/hour, a 1% cap allows only two units. They still need to meet the profit threshold.
- Compare **Opportunities** with **Managed slots**. The planner considers affordable alternatives across categories. Only the next verified bid is submitted. The rest are recalculated as offers and cash change.
- Automatic pricing may shift one GP toward the slower side. For example, an ask of 100 GP with 2 GP tax and one of 99 GP with 1 GP tax both return 98 GP. A partial fill can change the next stale check based on the current listing's progress.
- With **Use Research Data** enabled, check **Decisions → Verified execution** for a ranking discount after eight or more matching receipts. Estimates never count as realized profit.

## Use Research in 4.7.0

### Save and check account settings

1. After login, check the saved status beside **Realized UTC loss limit GP**, **Item %**
   and **Category %**. Refreshes leave edits in place. Editing alone does not change protection.
2. Select **Apply daily limit** or **Apply caps**, then confirm. Closing the dashboard
   after confirmation leaves the save running. Check the saved status before quitting
   the client. A confirmed zero disables that limit. An unreadable setting leaves the
   corresponding unedited field blank and pauses new bids and funding.
3. On reopening, restarting or reloading, check that the applied values appear for
   this account. Unconfirmed risk edits are discarded when the dashboard closes.
4. For **Item IDs** and a custom **Virtual GP**, press Enter, leave the field or close
   the panel to save a valid pair. **Escape** in Virtual GP restores inventory tracking
   for future sessions too. On upgrade, a saved manual portfolio supplies the initial
   IDs when available. Editing these fields does not restart the portfolio.

### Set Virtual GP

1. Open **Research** after login. Without a saved override, **Virtual GP** follows the latest verified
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


### Read a market pause

1. Open **Research → Risk**. In **monitor only** mode the observed ceiling
   does not cap trading GP. When **active**, check the market and its ceiling. F2P worlds
   and accounts with members items disabled use F2P data. On a members world
   with members items enabled, check the members-only ceiling first. The F2P
   ceiling still limits fallback buys.
2. Read **pending** and **counted** separately. Pending items can already have
   their own bids restricted. A temporary dip in volume needs another independent
   reading to count against the wider market. A price drop of at least 10% and
   more than one GP counts immediately.
3. Find the item by name or ID. A drop of 500 basis points means 5%. Flow shows
   the reference and current slower-side volumes. Each item contributes one to
   four votes based on its reference liquidity. The weighted percentage controls
   the ceiling, so the raw item count alone cannot explain a pause.
4. Check **fresh healthy** and **recovery**. Normally 20 healthy items qualify
   after five minutes. With at least 20 liquid F2P items and no confirmed stress,
   a smaller sample can qualify after six minutes. For 54 liquid items, that
   means three healthy items. Three qualifying steps restore up to 25 percentage
   points. Sparse evidence alone cannot raise the ceiling above 25% while shocks
   are pending. Keep the saved risk file when upgrading.
5. If the hourly report is delayed, look for **Degraded - verified 5m only**.
   The plugin rejects expired hourly data. During a pause it can reopen only
   the first 25% on three distinct completed buckets with at least 20 healthy
   items each and no observed adverse moves among the checked items. Full
   recovery and paper sampling require the hourly feed.

### Watch automatic paper trades

1. Start the plugin and log in. Open **Research → Auto paper**. Saved virtual
   wallets resume for this account. The first healthy market snapshot starts
   discovery automatically, even with **Execute offers** off. If the feed is
   degraded, wait for fresh prices and hourly liquidity to return.
2. Check the bid quantity. A bid is pending until later market evidence supports
   a simulated fill. Bids share one inventory-based budget. Simulated profits
   never add to your real inventory GP. Membership settings, excluded
   IDs, freshness, liquidity and after-tax margins affect new bids.
3. Close the dashboard if you like. Automatic evaluation continues. The four-hour
   strategy validation window does not delay bids. Use **Start paper**, **Stop paper**
   and **Resume paper** only for your separate manual experiment.

### Check why trading GP is zero

Open **Decisions** and read **Budget / committed** and **Portfolio stress**.
Check the overlay for the entry restriction. A free slot only means there
is room for an offer. The budget must also cover the order. Market recovery
can count healthy items that refresh in different minutes, once per step.
Inventory GP is your cash stack. Available GP also accounts for reserves, open
positions and the current risk ceiling. For a market pause, check **Research →
Risk** for recovery progress. Keep the saved risk data intact. A protected sale
can stay at its current price while other slots trade. Smart Logout checks all
managed slots and may return after one minute to recheck that sale.

### Upgrade with an existing journal

1. Stop the old plugin instance before loading the update. Keep the account
   journal, mirror, commit receipt and research files together. Existing
   configuration keys carry over.
2. With **Execute offers** off, check your purchases, sales and pending
   transfers against the GE, inventory and bank. If the journal reports
   a mismatch, preserve the files and inspect the log before trading.
   Avoid repeating a withdrawal or offer while the receipt is pending.
3. If a paper save fails during a reload, stop duplicate plugin instances
   and restart once to read the saved experiment. Use **Resume paper** for
   a stopped experiment. **Start paper** replaces its saved progress.

### Check the account before enabling offers

1. Open **Research** after login. Compare the saved item and category percentages
   and the UTC loss limit with your intended settings. The input fields start
   with the saved values. Editing a field leaves the saved values unchanged.
2. Use **Apply caps** or **Apply daily limit** and check the saved status again.
   Zero disables that particular limit. If a limit changed outside the plugin,
   review the account and restart to reload it, or explicitly apply your values.
3. Open **Risk** to check how much of the stress allowance remains. Lower
   liquidity can reduce several bids together. In **Report**, compare reserved
   GP with risk exposure. Unsold stock can still carry cost after a partial sale.
4. If funding stops, check the feed and limits before retrying. A cancellation
   before dispatch moves no GP. If a transfer is pending, let the plugin verify
   inventory and bank GP. Preserve your journal if the balances disagree.
5. For a live check, start with **Execute offers** off. Check virtual progress
   after closing and reopening the dashboard, then restart and verify the same
   account limits and transaction history. Confirm only one worker is active
   after a hot reload before enabling execution.

### Check a long-running session

1. Open **Research**, enter a valid item ID and click **Refresh report**.
   Look for **Feed**, **failed streak**, **stalls** and the hourly file count.
   Refresh again to compare readings. JVM heap includes the entire client.
2. If the market is unavailable, the next attempts wait 1, 2, 4, 8 and then
   15 minutes. A successful refresh restores the normal one-minute interval.
   Keep the plugin running. New offers still require fresh evidence.
3. If a download stalls, the watchdog requests interruption after 90 seconds.
   An overdue script tick is reported separately. Avoid starting a second
   instance or manually repeating a collection while the first is unresolved.
4. After a disconnect, let the plugin see the inventory and GE again. It checks
   interrupted receipts more than once. If **REVIEW** persists, inspect the
   transaction and the journal status in **Decisions** before changing stock.
5. For a journal capacity or integrity error, stop the plugin and back up the
   complete account folder before troubleshooting. Keep the primary file,
   mirror and commit receipt together. Never delete trade history to clear a warning.

Public hourly samples rotate at 30 days or 96 MiB, whichever comes first.
Closing the dashboard leaves the market worker and virtual research active.

### Check why the plugin is holding back GP

1. Open **Dashboard → Research → Risk**. Check **Market ceiling** first.
   At 0% automatic entries and new automatic funding wait. Existing positions
   still receive normal collection, review and exit handling.
2. Check **Exposure** and the two estimated losses. A stressed item receives an
   extra loss allowance in each scenario. These estimates do not change realized
   profit. You can still lose more GP than the simulation shows.
3. Compare the severe estimate with the allowance. For example, Balanced uses
   18% of 1,000,000 GP, or 180,000 GP. If existing positions would lose 150,000 GP,
   the remaining 30,000 GP supports at most 150,000 GP of ordinary bids at a 20%
   shock. Your reserve, item cap and other safeguards can reduce that further.
4. Look up the item ID under **Restricted items**. The list shows up to 100 items,
   most restricted first. A 0% item ceiling blocks only that item if the market
   remains open. Check **Decisions** for the effective budget and rejection counts.
5. Watch **clean samples**. Each set of three qualifying readings raises the
   ceiling by 25 percentage points. Repeated quotes and five-minute-only fallback
   feeds cannot accelerate recovery. Closing the dashboard leaves research active.

With manual capital settings, the scenarios are informational. The plugin
does not change your saved settings. Public sampling and virtual experiments
can continue with **Execute offers** off, during Smart Logout or during REVIEW.

### Check real offer predictions

1. Open **Dashboard → Research → Execution**. Your active first offers show
   the forecast at submission and the number of earlier verified receipts.
   With no evidence the starting estimate is 50%. Leaving execution off still
   runs public research, but virtual trades cannot train this account model.
2. Find the item ID and side. **Full** counts completely filled offers out of
   verified outcomes. A cancelled partial fill counts as a miss for this metric.
   Its actual items and GP still use normal transaction accounting.
3. Compare **Forecast mean** with **Full**. For 6 full fills from 8 receipts,
   the observed rate is 6 / 8 = 75% and the smoothed **Next estimate** is
   (6 + 2) / (8 + 4) = 66.7%. A lower **Brier** score means smaller prediction
   errors. The model describes fills before cancellation, with no fixed deadline.
4. **Learning** means fewer than eight receipts. **Ready** means enough evidence
   to evaluate automatic timing. **Rollback** means a weak adjusted group.
   Matching stable entries revert to ordinary pricing while the evidence persists.
   The 100% group includes adjustments that rounded to the original price.
5. Check **Performance** for account profit. Execution shows settled outcomes
   within each group. A trade can appear on both sides, so adding those GP
   figures would double count. The view displays up to 200 groups.

You can close the dashboard. Verified receipts still update the model, and the
public market worker continues during Smart Logout and transaction review.

### Compare strategies automatically

1. Start the plugin and open **Research → Strategy evaluation**. No item list or
   paper balance is required. Leave **Execute offers** off to observe only.
   Closing the dashboard, turning execution on, Smart Logout and REVIEW all leave
   the public market worker running while the plugin stays active.
2. Sort **5m samples** to check progress. A gap restarts the consecutive series.
   The plugin uses existing saved observations after a restart. It tracks up to
   256 liquid items every five minutes, so a particular item may be absent.
3. After 48 samples (about four hours), compare the two profile rows. The three GP columns show combined
   risk-adjusted test scores after fees and loss penalties. **100%** is the normal
   step. With a normal 8 GP step, **75%** moves 6 GP inside each side of the
   spread and **125%** moves 10 GP. These scores are virtual.
4. Sort **Passes** and read **Evaluation**. A validated setting needs three
   successful tests and the same training choice each time. Even 3 passes can
   leave pricing unchanged if the training choices differed. Enter the item ID
   and click **Refresh report** to inspect training choices and closed cycles.
5. Check **Decisions → Historical research** for the selected candidate's validated
   target and effective offsets. The adjustment is capped at ten percentage points
   and may round to zero GP. Manual market settings, Conservative pricing, weak or
   stale data and defensive mode keep the existing pricing. Research alone never
   places an offer. Use **Performance** to check actual settled profits.

### Check how research affects offers

1. Open **Decisions** after a market scan. Find **Historical research** under the top
   candidate. **Research neutral** means that the scanner used its normal calculation.
   The plugin needs at least 12 observations, a recent item profile and fresh live prices.
2. Read **score** as the adjustment to ranking, **time** as a multiplier on estimated
   duration, **capital** as the fraction of the existing item ceiling and **offsets** as
   the scale applied to pricing steps. For example, capital ×0.80 lowers a 50,000 GP
   ceiling to 40,000 GP. Other limits can lower it further.
3. Check **Estimated fills** for buy and sell times at the proposed quantity. The
   full cycle includes overhead and historical execution timing. These are estimates.
4. Use the existing manual market, timing or capital override to keep that part of
   your setup fixed. Turning automatic configuration off disables all three adjustments.
   Public sampling continues. Virtual profits never count as live profit or justify a bid.


### Discover items automatically

1. Start the plugin. Leave **Execute offers** off if you only want to gather data.
   Automatic research starts with the public feed, even if you close the dashboard.
   You can also keep it running alongside normal trading.
2. Open **Dashboard → Research → Automatic research**. You can leave the Item IDs
   and Virtual GP fields alone. The progress line shows feed health, discovered quotes,
   profiles retained, items sampled this pass, total observations, compressed storage,
   session minutes and the latest dataset timestamp.
3. Click **Virtual GP** to sort by simulated net. Check **Closed**, **Held** and
   **Samples** before comparing items. The public benchmark uses independent 100 million
   GP wallets for comparison. Account allocations appear in **Auto paper**. **Live flips** and **Live GP** come from completed
   trades on your account. A blank Live GP means there are no recorded completions.
4. Select a row, click **Use selected ID**, then **Refresh report**. Read the item's
   summary, historical prices and reconciled fill evidence. **Export report** saves
   the current report. Selecting a row never places an offer.

![Automatic research table with synthetic examples](images/automatic-research-v39.png)

**Spread GP** averages the high price minus the low price and applicable GE tax.
**Positive %** measures how often that spread was profitable before execution delays.
**Flow/h** estimates volume on the slower side. **Volatility %** measures variation
between sampled midpoint returns and needs at least three observations. Sampling
intervals vary. A high virtual profit alone gives no guarantee of a live fill.

**If the count stops rising**, check the feed status and **Last UTC**. The worker
waits for healthy hourly volume and two newer, fresh price timestamps. A five-minute-only
feed, unchanged quotes or another client already sampling this minute can produce zero
new observations. After a restart, allow a healthy refresh to reload saved profiles.
If both copies are unreadable, stop the plugin and back up the `market-v1/auto-v1`
folder before moving that folder aside to start fresh. Leave account journal files alone.

The first row controls the separate manual experiment. **Stop paper** pauses that
experiment only. The second row changes **real trading safeguards** for the logged-in account.

![Research charts with simulated observations](images/research-v35.png)

### Run a manual experiment alongside trading

1. Leave **Execute offers** on to trade normally during the experiment. Switch it off
   for research alone. Existing GE orders can still fill in scan mode.
2. Enter one to eight distinct **Item IDs** from Opportunities, separated by commas.
   For example, enter `558,554,562` and **Virtual GP** of `120000`. Each risk profile
   starts with 40,000 GP per item. Unused GP stays with that item.
3. Click **Refresh report**. Scroll to **Market** for 24-hour, 7-day and 30-day observations.
   A new installation starts with no historical observations. Leave the feed running to collect samples.
4. Look under **Hourly portfolio backtest** for three independent virtual wallets. Compare net GP,
   fees, maximum decline and units still held. Each run starts again with your entered GP.
   Each selected item needs at least three hourly samples. The first ID also drives the
   detailed collection-time and matched forecast summaries.
5. For a forward test, click **Start paper** once. Refresh the report later to see the
   running wallets at the top. They need new prices on both sides. Changing the fields
   alone does not reset them. Starting again replaces the previous experiment.
6. Close the dashboard if you like. Both simulations keep sampling through Smart Logout,
   full GE slots and REVIEW states while the plugin and market feed are running.
   Check **Decisions → Manual experiment** after returning. Members items use your last
   verified eligibility during logout.
7. **Stop paper** freezes the manual experiment. **Resume paper** continues it.
   After restarting, running experiments resume when the same account loads. Stopped
   experiments stay stopped. Both price timestamps must advance before another step.
   Use **Export report** before replacing the experiment if you want to keep a copy.

Simulated fills depend on subsequent observed prices and a limited fraction of observed volume.
A wallet can have unsold units. Its net GP covers sold units only. Queue position, exact intra-hour
price paths and execution delays are unknown. Use these results to compare assumptions.
Only verified live settlements contribute to the dashboard's realized GP.

### Limit how much a new bid can commit

Enter whole percentages from 0 to 100 in **Item %** and **Category %**, then select
**Apply caps** and confirm. Use 0 for each cap you want disabled. Check **Decisions →
Concentration** after applying. These limits persist for the account and affect real orders.

For example, with 100,000 GP of managed trading budget, a 20% item cap and a 40% category
cap allow up to 20,000 GP per item and 40,000 GP across runes. If rune offers already reserve
35,000 GP, another rune bid can use at most 5,000 GP. REVIEW reservations count too.
A partial sale still counts at least the cost of the unsold units. If saved caps change
during a submission, check the values and use **Apply caps** again to resume new bids.
The existing risk rules may lower the quantity further. Categories are estimates from
item names, so all unclassified items share **Other**. Existing offers stay in place.

### Interpret fill estimates

Under **Market**, check how many reconciled bids contributed to each rate. Any fill includes
partial purchases. Full fill means the entire request was purchased. The interval widens
with less evidence. Small samples show counts only. First-fill timing measures when the
plugin observed the fill and can include time offline. First-fill timing uses the latest
128 valid observations. Recovered orders and inconsistent clocks are excluded from timing.
Duration forecasts use up to 32 recent completed flips for that item, starting at three
matched estimates. A single unusually long flip has less influence on the median.

The latest 1,440 managed-capital and utilization observations persist per account. They
are usually one minute apart, with additional samples for verified bank changes.

### Set a daily loss limit

Enter a positive GP amount beside **Realized UTC loss limit GP**, click **Apply daily limit**
and confirm. A value of 10000 pauses new buys and new funding when today's net realized
result reaches −10,000 GP or worse. Existing orders can still fill. Sales, pending transfers
and recovery continue. This cannot guarantee a maximum loss. Trading becomes eligible again
when net GP recovers above the threshold or a new UTC day starts, subject to all other checks.

Check **Decisions → Portfolio protection** after a restart. The limit persists per account.
Enter 0 and confirm to disable it. It defaults to off. This setting also affects live trading
when you change it in scan mode.

### Read portfolio and diagnostic results

- **Portfolio** groups reservations by estimated item category. An effective position count
  near one means exposure is concentrated. A correlation warning indicates similar recent
  price moves. Missing data does not imply low risk.
- **Net mark** estimates the proceeds from selling verified held units at the latest low
  after estimated fees. Compare it with the acquisition cost. Unverified stock has no mark.
- **Charts** shows UTC settlement activity, realized drawdown, forecast error, utilization,
  managed capital and verified bank GP. Lines follow observation order. Blank hours have no
  settlements. Bank points appear only during verified bank visits.
- **Report** includes account results by entry profile, the top 20 realized earners and a
  calendar of the latest 90 settlement days. Older entries without a recorded profile are Unknown.
- **Refresh report** after a disconnect. Read the journal preview and compare each REVIEW
  row with the exchange, inventory and bank. Refreshing never archives or confirms a trade.
- **Export report** saves the displayed snapshot to a new text file. It includes balances,
  item names and performance. Review it before sharing.
