# KSP Standalone GE Flipper — User Guide

This guide explains how to use **KSP Standalone GE Flipper** based on the screenshots you provided. It covers the main configuration panels, the overlay, and every dashboard tab so you can understand what the plugin is doing while it runs.

---

## 1. What this plugin does

KSP Standalone GE Flipper is a **standalone Grand Exchange flipping plugin** for Microbot that:

- scans market opportunities on its own,
- opens and manages GE offers,
- tracks profit and performance,
- handles multiple GE slots,
- uses safety and recovery systems,
- optionally uses **Smart Logout** while waiting on offers.

It does **not** depend on Flipping CoPilot.

---

## 2. Recommended starting setup

For most users, the easiest way to start is:

- **Automatic configuration**: Enabled
- **Risk profile**: `Balanced`
- **Allow members items**: Disabled if you are F2P
- **Execute offers**: Enabled
- **Fund from bank**: Disabled unless you want the plugin to pull coins from your bank
- **Cancel stale offers**: Enabled
- **Reprice stale offers**: Enabled
- **Smart logout**: Enabled

That is also very close to the setup shown in your screenshots.

---

## 3. Main plugin configuration

### 3.1 General and Advanced Capital

![General and Advanced Capital Settings](images/configuration.png)

### General

#### Automatic configuration
When enabled, the plugin automatically calculates and adapts:

- usable trading capital,
- reserve amount,
- per-item exposure,
- pricing behavior,
- quantity sizing,
- stale timing and market thresholds.

This is the easiest mode to use.

#### Risk profile
Available profiles:

- **Conservative** — safer, slower, lower exposure.
- **Balanced** — the best default for most users.
- **Aggressive** — more risk, faster reactions, looser thresholds.

#### Allow members items
- **Off** for F2P accounts.
- **On** only if you are on a members world and want members items included.

#### Excluded item IDs
Use this if you want to permanently block specific items from being traded.

#### Execute offers
This must be enabled if you want the plugin to actually place and manage GE offers.
If disabled, it will effectively remain in scan / information mode.

---

### Advanced capital

These saved values apply when manual capital settings are enabled or automatic configuration is disabled. The saved budget and reserve also affect optional bank funding.

#### Use manual capital settings
Enable this only if you want to override the automatic capital logic.

#### Total trading budget GP
The total amount of GP you want the plugin to trade with.

In your screenshot:

- `350,000 GP`

This is the saved manual budget, not the effective automatic budget.

#### Maximum quantity
Caps how many units a single trade can request.

In your screenshot:

- `10,000`

Useful to stop the plugin from buying overly large stacks.

#### GP reserve
GP kept aside and not actively committed to trades.

In your screenshot:

- `20,000 GP`

This gives you a safety buffer.

#### Per-item capital cap GP
The maximum GP allowed in one item position.

In your screenshot:

- `150,000 GP`

This is important because it prevents one single item from consuming too much of your total budget.

---

### 3.2 Advanced Market and Session

![Advanced market settings](images/configuration.png)

![Session settings](images/session.png)

### Advanced market

#### Use manual market settings
Enable this only if you want to fully override automatic market logic.

#### Minimum net GP per item
The minimum expected net profit per item unit.

In your screenshot:

- `2 GP`

#### Minimum hourly volume
The minimum required liquidity.

In your screenshot:

- `500`

Higher volume usually means easier fills and safer flipping.

#### Minimum batch profit GP
The minimum estimated profit for the full trade batch.

In your screenshot:

- `500 GP`

#### Minimum ROI in basis points
`100 basis points = 1%`

In your screenshot:

- `100 bps` = `1%`

#### Maximum quote age in seconds
How old quote data is allowed to be before it is treated as stale.

#### Maximum price deviation
Controls how far prices are allowed to drift before the plugin avoids the item.

#### Pricing strategy
Controls how cautiously or aggressively entry / exit prices are set.

In your screenshot:

- `Balanced`

#### Block price drops (%)
Prevents new buys on items that look like they are dropping too hard.

In your screenshot:

- `10%`

---

### Session controls

With automatic timing enabled and manual timing disabled, Balanced uses a 15-minute base stale threshold (adjusted per offer), a two-minute online wait and a five-minute maximum rest. The saved timing fields below are manual values.

#### Use manual timing
Enable this if you want to manually override automatic timing.

#### Fund from bank
If enabled, the plugin can withdraw GP from your bank when needed.
Leave this **off** if you only want it to use inventory coins.

#### Cancel stale offers
If enabled, old stuck offers can be cancelled.

#### Stale after minutes
How long an unchanged offer may sit before being treated as stale.

In your screenshot:

- `15 minutes`

#### Smart logout
If enabled, the plugin can log out while waiting for offers.

#### Online wait minutes
How long the plugin stays online before it considers a Smart Logout.

In your screenshot:

- `5 minutes`

#### Maximum offline minutes
The maximum time the plugin is allowed to remain logged out during Smart Logout.

In your screenshot:

- `5 minutes`

#### Reprice stale offers
If enabled, stale offers can be retried at adjusted prices instead of only being cancelled.

#### Maximum reprices per offer
Limits how often an offer may be repriced.

In your screenshot:

- `3`

#### Maximum loss per trade
Stops repricing or selling below the configured acceptable loss threshold.

In your screenshot:

- `0 GP`

This means the plugin tries to avoid any intentional loss.

---

## 4. The in-game overlay

![In-game Overlay](images/overlay.webp)

The overlay is your quick live status panel.

### Key sections

#### Time running / Mode
Shows how long the plugin has been active and whether it is running in automatic mode.

#### Session
Shows the current high-level activity.

In your screenshot it shows:

- `Monitoring`
- `Waiting for BUYING Feather`
- `next logout check 01:47`

This means the plugin is currently waiting for one of its active buy offers and is counting down to the next Smart Logout eligibility check.

#### Free spaces / GE stacks
Shows your inventory space and tradeable stack situation.

#### Occupied / free
Shows GE slots in use vs free slots.

In your screenshot:

- `3 / 0`

Meaning all available F2P slots are currently used.

#### Owned offers
How many offers belong to the plugin.

#### Inventory coins
How much GP is currently in your inventory.

#### Capital & Recovery
This section explains how capital is currently divided.

Example fields:

- **Budget after reserve**
- **Bank coins**
- **Committed GP**
- **Restoring transactions**

If you see `Restoring transactions - GP verified`, the plugin is confirming or maintaining transaction state safely.

#### Managed transactions
Each active trade is shown here.

For each item you see values like:

- item name,
- phase (`BUYING`, `SELLING`, `REVIEW`, etc.),
- quantity requested / bought / sold,
- buy and sell prices,
- net / GP per hour,
- capital growth,
- lifetime net,
- flips / mean ROI.

#### Market
Shows quote snapshot freshness and how many items were scanned / considered eligible.

---

## 5. Dashboard overview

The dashboard gives a much deeper view than the overlay.

![Performance Dashboard](images/performance.webp)

At the top you can see the most important summary cards:

- **Session profit**
- **Realized GP/hour**
- **Lifetime profit**
- **Session win rate**
- **Estimated open profit**

From your screenshot:

- Session profit: `+15,365 GP`
- Realized GP/hour: around `+9.8k GP/hour`
- Lifetime profit: `+15,365 GP`
- Win rate: `87.5% (7/8)`
- Estimated open profit: `+61,276 GP`

### Important note

- **Realized profit** = already confirmed profit from settled trades.
- **Estimated open profit** = projected profit on currently active offers, not guaranteed profit yet.

---

## 6. Dashboard tabs

---

### 6.1 Performance tab

![Performance Tab](images/performance.webp)

This tab shows your performance over:

- Session
- 24 hours
- 7 days
- Lifetime

Columns include:

- **Flips**
- **Wins**
- **Losses**
- **Cost GP**
- **Received GP**
- **Net Profit (GP)**
- **Mean GP**
- **Mean ROI %**

It also includes two charts:

#### Cumulative realized profit
Tracks realized profit over time.

#### Trading capital growth
Tracks growth of capital based on realized performance.

Use this tab when you want the clearest high-level summary of how well the flipper is doing.

---

### 6.2 Managed slots tab

![Managed Slots Tab](images/managed-slots.webp)

This tab shows currently active plugin-managed trades.

The header also summarizes:

- open transactions,
- committed GP,
- number of reviews,
- number of isolated reviews,
- pending collections.

Columns include:

- **Slot**
- **Item**
- **State**
- **Est. profit (GP)**
- **Requested**
- **Bought**
- **Sold**
- **Buy GP**
- **Sell GP**
- **Committed GP**

In your screenshot, the plugin is actively buying:

- Air rune
- Fire rune
- Feather

This tab is the best place to see what each occupied GE slot is doing in real time.

---

### 6.3 Decisions tab

![Decisions Tab](images/decisions.png)

This tab explains **why** the plugin is making certain choices.

It shows things like:

- total capital,
- reserve and item cap,
- budget vs committed GP,
- minimum net threshold,
- stale / online / rest timings,
- ROI / volume / age rules,
- last scan summary,
- last top candidate,
- current pricing logic,
- allocation and unit limit,
- per-item stale behavior.

This is one of the most useful tabs when debugging or understanding behavior.

Examples from your screenshot:

- `Capital`: inventory plus managed exposure excluding unconfirmed bids
- `Reserve / item cap`
- `Current pricing`: `CONSERVATIVE`
- `Last top candidate`: `Coal`
- item-specific lines such as `Air rune`, `Fire rune`, `Feather` with stale logic.

If you ever wonder **“why did the plugin buy this?”** or **“why is it not buying that?”**, check this tab first.

---

### 6.4 Opportunities tab

![Opportunities Tab](images/opportunities.png)

This tab lists the current ranked opportunities found by the market scan.

Columns include:

- **Item**
- **ID**
- **Buy**
- **Sell**
- **Qty**
- **Est. net GP**
- **Est. GP/h**
- **Flow floor**
- **Limit left**
- **Trend**

Items shown in your screenshot include:

- Coal
- Pure essence
- Mind rune
- Gold bar
- Grapes
- Sapphire
- Iron ore
- Emerald
- Swordfish

Use this tab to understand what the plugin currently believes are the best candidates and how they rank.

---

### 6.5 Transactions tab

![Transactions Tab](images/transactions.png)

This tab is your historical trade journal.

It includes:

- a filter box,
- CSV export,
- archive actions for reviewed trades,
- sortable historical records.

Columns include:

- **Started UTC**
- **Seconds**
- **Item**
- **ID**
- **Requested**
- **Buy limit GP**
- **Bought**
- and additional trade fields to the right.

Use this tab when you want to:

- inspect previous trades,
- review stuck / reviewed transactions,
- export results,
- verify trade history.

---

### 6.6 Item performance tab

![Item Performance Tab](images/item-performance.png)

This tab groups results **per item**.

Columns include:

- **ID**
- **Item**
- **Flips**
- **Wins**
- **Losses**
- **Sold**
- **Net Profit (GP)**
- **ROI %**
- **Budget %**
- **Last exclusion end UTC**

Examples in your screenshot:

- Coal
- Chaos rune
- Law rune
- Cosmic rune
- Pure essence

This is the best place to evaluate which items have historically performed well or badly for your account.

---

## 7. How to use the plugin step by step

## Step 1 — Prepare your account

Before starting:

- Stand at the Grand Exchange.
- Have enough coins in inventory.
- Keep at least a bit of inventory space free.
- Disable other GE trading plugins for the same account.

If you are F2P:

- keep **Allow members items** disabled.

---

## Step 2 — Set your configuration

Recommended beginner setup:

- Automatic configuration: **On**
- Risk profile: **Balanced**
- Execute offers: **On**
- Open dashboard and history: **On**
- Cancel stale offers: **On**
- Reprice stale offers: **On**
- Smart logout: **On**
- Fund from bank: **Off** unless you specifically want it

If you want more control later, enable the manual capital or market sections.

---

## Step 3 — Start the plugin

Once started, the plugin will:

1. scan the market,
2. choose candidates,
3. allocate capital,
4. place buy offers,
5. monitor those offers,
6. collect / sell when appropriate,
7. track realized and estimated profit.

---

## Step 4 — Watch the overlay

The overlay is best for quick checks.

Pay attention to:

- `Monitoring`
- `Waiting for BUYING ...`
- `next logout check MM:SS`
- `Occupied / free`
- `Committed GP`
- `Quote snapshot age`

If all slots are full and everything is normal, it is expected for the plugin to spend time waiting.

---

## Step 5 — Use the dashboard for detail

Use the tabs like this:

- **Performance** → overall results
- **Managed slots** → current active trades
- **Decisions** → why it made a decision
- **Opportunities** → what it wants to trade next
- **Transactions** → detailed history / review tools
- **Item performance** → historical best and worst items

---

## 8. Understanding Smart Logout

With Smart Logout enabled, the plugin can:

- wait online for a while,
- decide that no action is needed for the moment,
- log out,
- later log back in,
- reopen the GE,
- reconcile current offers,
- resume monitoring.

The overlay now shows the live countdown for the **next logout check**.

Example from your screenshot:

- `next logout check 01:47`

That means the plugin is still in its online monitoring window and has not yet reached the next Smart Logout decision point.

---

## 9. Interpreting profits correctly

The dashboard separates **realized** and **estimated** profit.

### Realized profit
Already locked in from confirmed settled trades.

### Estimated open profit
Potential profit from active offers that are still open.

In your screenshots:

- Realized / session profit: `+15,365 GP`
- Estimated open profit: `+61,276 GP`

That does **not** mean you have fully earned `76k+ GP` yet.
It means:

- `15,365 GP` is already realized,
- `61,276 GP` is currently projected if open positions complete as expected.

---

## 10. Good beginner practices

- Start with **Balanced** risk profile.
- Keep **Automatic configuration** enabled at first.
- Use modest capital until you trust the setup.
- Keep **Fund from bank** off unless needed.
- Check **Decisions** if behavior seems confusing.
- Check **Managed slots** first if an offer looks stuck.
- Check **Transactions** for historical review or archive actions.
- Check **Item performance** to learn which items perform best.

---

## 11. Quick explanation of your current screenshots

From the provided screenshots, your setup currently shows:

- Automatic mode enabled
- Balanced profile
- F2P-style setup (`Allow members items` disabled)
- Execute offers enabled
- Cancel stale offers enabled
- Reprice stale offers enabled
- Smart logout enabled
- 3 active buy offers:
  - Air rune
  - Fire rune
  - Feather
- Approx. `15,365 GP` realized profit
- Approx. `9.7k–9.8k GP/hour` realized rate
- Approx. `61,276 GP` estimated open profit
- A win rate of `87.5%`

Overall, that looks like the plugin is actively functioning and currently in a normal **monitoring / waiting** state with all F2P GE slots occupied.

---

## 12. Simple recommended preset

If you want a straightforward preset based on your screenshots, use:

```text
Automatic configuration: ON
Risk profile: Balanced
Allow members items: OFF (for F2P)
Execute offers: ON
Use manual capital settings: OFF
Use manual market settings: OFF
Use manual timing: OFF
Fund from bank: OFF
Cancel stale offers: ON
Stale after minutes: 15
Smart logout: ON
Online wait minutes: 5
Maximum offline minutes: 5
Reprice stale offers: ON
Maximum reprices per offer: 3
Maximum loss per trade: 0
Open dashboard and history: ON
Show session results: ON
Show lifetime results: ON
```

---

## 13. Final notes

This plugin is best used when you want:

- autonomous GE flipping,
- multiple-slot trading,
- recovery-aware transaction handling,
- detailed analytics,
- and optional Smart Logout behavior.

If you want, I can also turn this into:

1. a **cleaner release-ready README.md**,
2. a **short quick-start guide**, or
3. a **Discord-friendly formatted guide / release post**.
