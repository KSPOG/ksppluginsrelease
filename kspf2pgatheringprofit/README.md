# KSP F2P Gathering Profit

[Quick start and troubleshooting](GUIDE.md) • [Recipes](RECIPES.md) • [Dev changelog](CHANGELOG.md)

Profit-oriented F2P gathering, combat, Cooking, Crafting and Smithing for `KSPOG/ksppluginsrelease`.

## Modes

The Skill selector includes `AUTO`, `MINING`, `WOODCUTTING`, `FISHING`,
`COMBAT`, `COOKING`, `CRAFTING`, and `SMITHING`.

**AUTO now compares the expected profits** of unlocked gathering methods, safe
combat candidates and profitable Cooking/Crafting/Smithing recipes that can
actually be made from available bank or inventory stock. Select a skill to
restrict the method family. `Combat in Skill AUTO` and `Processing in Skill
AUTO` both default to **enabled** and can be switched off independently.
For combat, `Combat style = AUTO` now chooses an appropriate melee/Ranged
style based on skills and available gear. `Combat target = AUTO` selects
the most attractive eligible monster.

The automatic planner makes one initial bank audit when processing is
enabled, then periodically re-evaluates market value and available supplies.
It will not intentionally initiate higher-risk combat without the separate
dangerous-target opt-in. The objective and GP/XP weighting are shared across
method families; XP comparisons outside gathering are conservative
heuristics rather than measured rates.

**Processing now supports optional automatic GE purchases** for missing
recipe ingredients and tools, subject to coin reserve, spending limits and
a positive projected profit margin. It does not purchase unrelated supplies,
perform quests, or borrow other plugins' GE offers.
`Projected margin/h` is an estimate based on GE prices, recipe throughput,
input costs and an estimated 2% sale tax; it excludes travel and other
unmodeled expenses. Do not treat it as guaranteed profit.

Select **Skill = COMBAT** to activate the independent combat controller.
`Combat target = AUTO` picks the strongest appropriate supported candidate
based on level recommendations and a comparative guide estimate. It can travel
automatically to the straightforward surface chicken/cow fields; other targets
are selected in AUTO only when their NPCs are already loaded nearby.
Dangerous nearby targets (Ogresses, Ankou, Chaos Dwarves, Lesser Demons,
Dark Wizards) additionally require **Auto-select dangerous combat**.
This option defaults to **off**.

**High-level dungeon and quest-gated targets:** choose the target manually and
walk into the correct room first. This version does not claim to solve
The Corsair Curse, dungeon doors, ladders, keys or safespot navigation.
For Ogress Warriors/Shamans, you must have access to Corsair Cove Dungeon.

### Supported combat targets

| Target | Recommended combat | Recommended Ranged if chosen | Navigation | Profit basis |
|---|---:|---:|---|---|
| Chickens | 1 | 1 | Surface routing | Feathers |
| Cows | 12 | 1 | Surface routing | Cowhides |
| Monkeys | 5 | 1 | Nearby only | Monkey bones |
| Bears | 30 | 1 | Nearby only | Bear fur |
| Imps | 25 | 1 | Nearby only | Beads/talismans |
| Wizards | 25 | 1 | Nearby only | Runes |
| Dark Wizards | 41 | 40 | Nearby only | Runes/talismans |
| Monks of Zamorak | 40 | 1 | Nearby only | Runes |
| Hill Giants | 40 | 30 | Nearby only | Big bones, limpwurt roots, giant keys |
| Elemental Wizards | 40 | 31 | Nearby only | Talismans |
| Moss Giants | 55 | 40 | Nearby only | Big bones, mossy keys |
| Flesh Crawlers | 40 | 1 | Nearby only | Runes |
| Giant Spiders | 55 | 40 | Nearby only | Secondary/XP |
| Lesser Demons | 65 | 50 | Nearby only | Rune drops |
| Chaos Dwarves | 60 | 40 | Nearby only | Muddy keys, runes |
| Ankou | 65 | 50 | Nearby only | Runes |
| Ogress Warriors | 70 | 60 | Nearby only, quest area | Rune drops, runes |
| Ogress Shamans | 85 | 80 | Nearby only, quest area | Rune drops, runes |

The surface destinations are the Lumbridge north chicken farm (3229,3298,0)
and east cow field (3252,3270,0). The controller will never intentionally
route a high-level target through an unknown locked dungeon entrance.

The levels are **conservative automation recommendations**, not game-enforced
requirements. The guide estimates come from the OSRS Wiki F2P money-making
guide and may include processing or gameplay steps this plugin does not do.
Guide estimates are for comparison only and are *not* net earnings.

**Not yet automated:** Magic spell selection/casting, Obor, Bryophyta,
safespot positioning, tanning cowhides, and quest/key acquisition.
Do not enable riskier targets on an unprepared account. With
**Avoid Wilderness** enabled, combat also refuses to run on Wilderness,
PvP and Deadman worlds.

### Combat gear and food

`Combat style` is `AUTO`, `MELEE` or `RANGED`. With **Prepare combat weapon**
enabled, the controller can withdraw/equip the highest available level-
appropriate **scimitar** or **shortbow**, plus suitable **arrows** for Ranged.
It does **not** automatically select full armour or configure autocast.
Bring the best F2P defensive armour your Defence level permits and a
strength/power amulet if available.

Suggested gear progression:

- Beginner melee: bronze/iron scimitar; bronze/iron armour
- 5–30 Attack: steel/black/mithril/adamant scimitars as unlocked
- 40+ Attack: rune scimitar with strong F2P armour
- 1–30 Ranged: shortbow, oak, willow, then maple shortbow
- Higher Ranged: maple shortbow and usable arrows, green dragonhide
  at 40 Ranged (some pieces also require Defence)

Food is configurable (default `Trout`). The controller eats at the
configured HP percentage, attempts to bank when food is exhausted and
stops attacking if critically low on HP without food. A missing food
bank stock triggers a 30-second retry guard instead of a rapid bank loop.
Combat food and ranged ammunition still require bank stock; only the
supported processing recipes automatically purchase required GE inputs.

### Combat looting and accounting

- Attacks only the configured monster within a bounded local radius.
- Avoids attacking already engaged NPCs.
- Takes only **owned and lootable** ground items in range, above the minimum
  GP threshold or explicitly named in the monster's preferred drops.
- Allows one pending Take to resolve before trying another.
- Banks when inventory is full; keeps food, arrows and carried weapons.
- Displays `Guide GP/h*` and `Loot GP/h**` separately. Measured loot
  counts only confirmed inventory increases and GE-priced items.
  It is **gross loot value**, not net profit; food, arrows, runes, GE
  taxes, and key value are not subtracted. Drops with no trade price count
  as 0 GP but may still be collected.
- Counts combat XP separately from gathering XP.

## Cooking, Crafting and Smithing processing

Choose **Skill = COOKING**, **CRAFTING** or **SMITHING** to restrict
processing to one skill, or set Skill to **AUTO** to compare processing
against gathering and combat. The `Processing recipe` dropdown provides
an optional fixed recipe. `AUTO` chooses the best available recipe with
a positive modeled margin.

| Skill | Supported F2P recipes | Minimum level |
|---|---|---|
| Cooking | Chocolate dust, Pastry dough, Pie shells | 1 |
| Cooking | Uncooked berry pies | 10 |
| Cooking | Chocolate cakes | 50 |
| Crafting | Soft clay | 1 |
| Crafting | Cut sapphires, emeralds, rubies, diamonds | 20, 27, 34, 43 |
| Smithing | Bronze, iron, silver, steel, gold, mithril, adamantite, runite bars | 1, 15, 20, 30, 40, 50, 70, 85 |

For Cooking and Crafting, items are combined from the bank using Microbot's
inventory-combine and production-widget helpers. For Smithing, the controller
visits the **Al Kharid furnace at (3273, 3186, 0)** and smelts the selected
bar. It bank-deposits the results and refills the inputs between batches.
The iron recipe uses a 50% furnace success assumption when estimating
profit. No item or bar is assumed unlocked merely because its market rate
is high: the required skill level and materials must be available.

Processing reports output value and **approximate realized margin**.
The estimate assumes inputs were valued at current GE prices, not their
historical purchase cost, and does not model every failed production or
secondary container return. Full equipment/recipe execution and live
smelting-widget behavior must still be verified in the client.

## Existing gathering methods

Mining: Copper, Tin, Iron, Coal, Mithril, Adamantite, Runite.

Woodcutting: Trees, Oak, Willow, Yew.

Fishing: Shrimps/Anchovies, Trout/Salmon, Lobster, Tuna/Swordfish.

Original gathering progression, world hopping, tools, banking and Karamja
ferries remain in their original modes.

## Sources

- [OSRS Wiki F2P money making](https://oldschool.runescape.wiki/w/Money_making_guide/Free-to-play)
- [F2P melee training / recommended equipment](https://oldschool.runescape.wiki/w/Free-to-play_Melee_training)
- [F2P Ranged training](https://oldschool.runescape.wiki/w/Free-to-play_Ranged_training)
- [Corsair Cove Dungeon access](https://oldschool.runescape.wiki/w/Corsair_Cove_Dungeon)

## v0.0.10 Source Loader compatibility

- Uses RuneLite's standard `net.runelite.api.ObjectID` constants for
  copper/tin rock identification. The `gameval.ObjectID` variants were
  missing in the loader's compilation environment.
- Uses the Microbot tile-object cache and `Rs2TileObjectModel.click("Smelt")`
  for furnace interaction, avoiding a direct dependency on the unavailable
  `util.gameobject.Rs2GameObject` package.
- No changes to method selection, pricing or existing recipes.

## v0.0.11 Bank-loop fix

- The initial bank audit no longer closes a bank that the selected
  processing recipe must immediately reopen.
- AUTO can evaluate its choices while the bank is open. If a
  processing recipe wins, the processing controller takes over the
  open bank and withdraws inputs without travelling away first.
- Bank opening requests are serialized: one request is dispatched
  while idle, then movement and the active walker route are allowed
  to complete; if neither is active, retries are limited to one every
  eight seconds.
- Logs now show the recipe, inventory input counts, bank-travel
  progress and any subsequent retry, making future loops diagnosable.

## v0.0.12 Accessible F2P bank routing

- All bank requests from the gathering, processing and combat controllers
  now use a shared F2P-specific bank router, rather than a nearest-bank
  discovery that may select inaccessible Cook's Guild or members banks.
- The router chooses from known accessible F2P bank locations using the
  coordinates provided by Microbot's BankLocation catalogue.
- The selected bank remains fixed for the duration of a trip. A new
  bank walk is not sent during movement or an active walker route.
- The plugin only attempts Bank interactions upon reaching the selected
  bank; no distant or guild-only Bank interaction is attempted.
- The destination is reset when banking completes or when the plugin starts.

## v0.0.13 Cook's Guild bank interaction fix

- The v0.0.12 F2P destination whitelist correctly selected the Grand
  Exchange, but the **global** `KspVerifiedBank.openBank()` helper then
  found an unrelated loaded bank object inside Cook's Guild.
- The F2P-specific bank router now selects only a local `Bank booth`
  or `Banker` within 12 tiles of its approved bank anchor **and**
  within 9 tiles of the player. Entities outside either constraint
  cannot receive a Bank click.
- Bankers are now a fallback if no nearby reachable bank booth is found.
- The plugin logs the exact selected booth ID/coordinates or Banker
  coordinates before interaction, and logs missing targets without
  redirecting the player to another guild or restricted destination.

## v0.0.14 Grand Exchange and production reliability

- **Auto Buy / Sell:** The **Grand Exchange Automation** section enables
  GE trading (default on), buying missing processing inputs, and selling
  verified outputs gathered, looted or produced during this plugin run.
  Only these tracked quantities may be sold; unrelated bank contents
  are never intentionally liquidated.
- **Profit checks:** Compare current estimated output sell prices with
  input buy prices, estimated GE tax and processing throughput. Reject
  insufficient-margin production purchases, missing market prices and
  orders above the configured budget/coin reserve.
- **Sale batching:** Defaults to selling after 25,000 GP of tracked outputs
  or 20 minutes, whichever happens first. This avoids returning to GE
  after every Al Kharid furnace batch. When more inputs cannot be
  afforded, queued outputs can be sold earlier to replenish coins.
- **Offer state:** One plugin-owned GE offer at a time; uses available F2P
  slots and waits for live slot state and collection acknowledgement.
  No modification, cancellation or collection of unrelated GE offers.
  A partial/unconfirmed or long-running offer pauses for manual review
  rather than generating duplicate purchases or sales.
- **Banking:** When banking, choose the nearest accessible whitelisted
  F2P bank based on the player location. If a stale GE bank destination
  is still pinned after travelling to Al Kharid, reselect Al Kharid Bank
  when no bank walk is active. GE trading itself must still travel to
  the Grand Exchange.
- **Furnace:** Clicking Smelt to open the interface is now a separate
  acknowledgement step from choosing Make-All. While production is
  active, wait for inventory progress; after 12 seconds without
  progress retry, with a maximum of three attempts.
- **Bank actions:** Withdraw/deposit operations wait for inventory
  acknowledgment before retrying; no repeated every-tick clicks.
- **Overlay:** Shows GE state, approximate trade spend and sale value.

**Accounting note:** GE spend/sale totals currently use order prices
rather than the exact confirmed fills; they are estimates, not realized
profit. Unfilled offers, trade limits, price changes, travel, consumables
and other market risks still require careful live testing.

## v0.0.15 Exact fishing actions and NPC matching

- Fix shrimps/anchovies: invoke the literal NPC menu action `Small Net`,
  **not** `Net`. The item/tool name remains `Small fishing net`.
- Check RuneLite's live `NPCComposition.getActions()` before interacting.
  Fishing spots all share the NPC name `Fishing spot`, but do not
  all expose the same actions. The selected NPC must expose the exact
  requested action (`Small Net`, `Lure`, `Cage` or `Harpoon`).
- If no such fishing spot is loaded within the local 20-tile query, do
  not issue an invalid click or cycle through incorrect actions.
  Show a readable status and throttle diagnostics to 15 seconds.
- Verified Microbot's `Rs2NpcModel.click(String)` matches menu actions
  case-insensitively and KSP Direct Fishing uses `Small Net`.

## v0.0.16 Fishing bank/loadout false-stop fix

- Fix the reported `Stopped: Bank/loadout` at Draynor while beginning
  `SHRIMPS_ANCHOVIES`. The plugin previously counted every 600ms tick
  where the character was still walking to, or opening, the bank as a
  failed loadout attempt. Five pending ticks could exceed the failure
  limit before the banker became available.
- Walking and opening the bank are ordinary pending states; only real
  failed operations should increase the failure counter.
- Skip the initial/repeated bank loadout entirely when the character
  already carries the required usable tool, including `Small fishing net`.
- Once a bank visit is actually required, retain the nearest accessible
  F2P bank routing and do not route to inaccessible Cook's Guild.

## v0.0.17 Inventory-first AUTO and compact overlay

- AUTO now considers compatible methods using the inventory before its first
  processing-bank audit. If the selected gathering method already has its
  required tool/bait/coins, or the selected processing recipe already has all
  required inventory ingredients/tools, it starts immediately without banking.
- The initial bank audit remains available when the selected method cannot
  start from inventory, and normal inventory-full banking and actual
  out-of-supply restocking still work.
- The overlay has a wider, grouped Activity / Profit / Session layout,
  a readable method name, and a compact GE status instead of a wrapping
  sentence. Queued sale value is shown in its own row, without parsing a
  status string or performing price lookups from the render thread.
- XP, location, runtime and GP rates remain visible; failures and completed
  GE trade estimates are shown when relevant.

**AUTO bank audit tradeoff:** inventory-ready starts intentionally defer
the initial bank scan; higher-profit methods requiring banked ingredients
may not be considered until a later bank refresh/re-evaluation.

## v0.0.18 Ignore inactive bank booth objects

- Fix an observed bank-interaction loop at Draynor: object `10527` is
  named `Bank booth` but Microbot reports `actions=[]`, so it cannot
  perform `Bank`. Earlier code chose the nearest object only by name
  and reachability and retried it indefinitely.
- The F2P bank selector now queries RuneLite's **effective object
  composition and actions** before selection. Select only nearby,
  reachable booths whose actual menu contains the `Bank` action.
  Non-interactive variants are ignored even when they are closer.
- Search nearby reachable **Banker** NPCs with a verified `Bank`
  menu action as a fallback. A booth click returning false does not
  prevent trying a valid nearby Banker.
- Leave a five-second bank-widget acknowledgement window after
  interaction and throttle missing-target warnings to 15 seconds.
- Preserve the chosen nearest **accessible F2P bank** and existing
  distance restrictions that exclude Cook's Guild and far-away objects.

## v0.0.19 Active skill level and XP progress

- Add a dedicated **SKILL PROGRESS** section with the current real
  level, a native RuneLite per-level XP progress bar, the percentage
  completed, and XP remaining to the next level.
- The bar follows the active skill when `Skill=AUTO` changes the chosen
  method: Mining, Woodcutting, Fishing, Cooking, Crafting or Smithing.
- **Combat** displays the session's most-trained main combat skill
  (Attack, Strength, Defence, Ranged, Magic or Prayer), plus a separate
  Hitpoints progress bar. At the start of combat, default to the
  configured Melee/Ranged style until XP gain identifies the active skill.
- Use RuneLite's real skill level and XP values and the official
  `Experience.getXpForLevel` thresholds, not boosted skill levels.
  For level 99, show a full bar with a max-level label and no invalid
  level-100 XP request.
- Sample the client-thread skill state at most once per second to avoid
  repeated reads or UI-induced performance loss.

## v0.0.20 Readable location names

- The overlay's **Location** row shows the selected destination by a
  readable, stable in-game area name, not `x,y` tile coordinates.
- Examples: `3086,3229` → `Draynor Village Fishing Spots`;
  `3104,3424` → `Barbarian Village Fishing Spots`;
  `2924,3178` → `Musa Point Fishing Spots`.
- Named destinations cover the known fishing, mining and woodcutting
  points in `GatheringMethod`, plus routed Lumbridge chickens/cows
  in `CombatProfitMethod`. Underground mines and Wilderness runite
  use separate descriptive names.
- Combat methods that select nearby loaded NPCs without a fixed
  destination display `Nearby combat area`. Unrecognized gathering
  anchors use their skill's area type rather than guessing a town.
- Coordinates remain unchanged internally for pathfinding, banking
  and area restrictions. This is a **presentation-only** improvement.

## v0.0.21 OSRS Wiki price outage handling

- Fix an observed error flood from the plugin's `KspF2pProfitGe.quote()`
  when Microbot's shared `Rs2GrandExchange.getRealTimePrices` fails
  to parse a malformed/HTML OSRS Wiki response (reported item IDs 321/317).
- Cache each item ID's successful high/low quotes for 2 minutes and
  prohibit offers based on data older than 10 minutes.
- On missing/malformed data, negatively cache failed lookups and retry
  with backoff starting at 2 minutes, doubling up to 15 minutes.
  In particular, do NOT fetch price data on every 600ms script loop.
- Protect against propagated runtime exceptions; keep the GE status
  readable, logging one plugin warning on the first failure.
- If any queued sale lacks a price, do not claim a partial queued
  sale valuation and never submit a speculative GE order.
  Keep its items queued and allow gathering to continue. Only
  a processing task explicitly blocked on selling to fund the
  next input batch is paused for missing prices.
- The shared Microbot GE utility may still log a malformed response
  once on each bounded retry. This plugin change does not rewrite
  or relax the JSON parser or silently hide upstream errors.

## v0.0.22 Purchase missing gathering tools and bait

- **Buy missing inputs** now applies to gathering, not just Cooking,
  Crafting and Smithing recipes. If the nearest F2P bank has no required
  `Fly fishing rod`, `Small fishing net`, `Lobster pot`, `Harpoon`
  or `Feather`, the plugin attempts a guarded Grand Exchange purchase.
- If the account lacks any usable mining pickaxe or woodcutting axe
  in inventory, equipment and bank, it can buy a Bronze pickaxe or
  Bronze axe as a starter tool instead of stopping permanently.
- Uses Microbot's item search for an **exact name match** and the
  existing Grand Exchange offer, collect and bank-stock verification
  lifecycle. Never marks a required item as acquired until it exists
  in inventory/bank; no duplicate offers while pending.
- Enforces `Enable GE automation`, `Buy missing inputs`, `Max GE
  spending`, `Coins to reserve`, current coin balance and reliable
  prices. If funds are insufficient, may sell queued outputs first
  when permitted. Otherwise show a clear blocked input/status rather
  than calling `halt("Missing ...")`.
- Feathers use the configured batch units (minimum one) capped at
  the refill threshold; this avoids automatically attempting a large
  purchase that exceeds a small spending limit.
- Karamja ferry coins are *not* purchasable items; they must come
  from coins in inventory/bank or legitimate GE sale revenue.

**Important:** a configured maximum purchase amount of **100 GP**
can prevent buying required tools if their current estimated market
price is higher. Increase this cap or supply the tools in the bank.

## v0.0.23 GE adaptive offer prices and collection

- Reprice an active, unfilled **plugin-owned** GE offer after a
  configurable delay (default 2 minutes), using a configured change
  (default 5%): **raise BUY prices**, **lower SELL prices**.
  Each offer permits at most 3 automatic adjustments by default.
- All buy price increases obey `Max GE spending`, and the usual
  reserve/available-coins checks apply when placing replacements.
  Sell repricing is bounded below by 75% of the original quote.
  A current setting of 100 GP cannot authorize repricing a 394 GP
  existing offer upward.
- Cancel only the exact slot and original item/price/quantity owned
  by this running plugin. Never use general-purpose abort-all,
  name-based cancellation or cross-slot collection.
- Collect completed/cancelled offers into the bank using the **GE
  overview Collect button** when other offers have no collectable
  items or refunds. When another offer has collectable contents,
  use Microbot's single-slot collect instead to avoid interfering
  with other player/plugin offers.
- Read `GrandExchangeOffer.getQuantitySold()` before collecting:
  account for partial fills and refund, then relist only the
  remaining quantity at the adjusted price **after** confirming
  the original slot is empty and purchased items reached the bank.
- Fail closed on unexpected slot ownership, missing cancellation
  acknowledgement or inability to confirm GE collection.
- The script does not automatically adopt GE offers placed by a
  previous plugin session; these require manual review/collection
  before the available F2P slots can be reused.

## v0.0.24 Source Loader compile fix and bank/GE handoff

- Fix both Source Loader compiler errors in v0.0.23:
  `GrandExchangeOffer.getPrice()` and `getSpent()` are exposed
  as `long` by the installed API. The GE snapshot now preserves
  the full `long` values instead of assigning them to `int`.
- Fix repeated bank open/close during gathering input procurement:
  while a tool or consumable is missing, the loadout controller
  **does not close the bank** when the GE purchase controller has
  taken over (or is waiting on a price/budget guard).
- The GE purchase controller is the sole owner of coin withdrawal
  and bank-to-Exchange transitions. After withdrawing coins or
  closing the bank, it waits three seconds before further GE actions.
- The previous version can be rolled back automatically by Source
  Loader because its source did not compile. Confirm the loader
  reports successful compilation of **v0.0.24** before checking
  live behavior.
- Log spam from third-party `AccountStatusManager` showing
  `Item container was null!` is separate and not changed here.

## v0.0.25 Blocked GE purchase diagnostics and bank-idle fix

- Fix the visible `Waiting to retry GE purchase` loop when
  `Buy missing inputs` is enabled but an input cannot be bought.
  In v0.0.24, spending-cap and insufficient-coin conditions were
  cached as 30-second failures; each loadout tick retried bank
  inventory actions while the reason was hidden.
- A **spending cap is not a transient request failure**. Show
  `Buy blocked: raise spending cap` and recheck the current config
  on every pass; a raised cap can immediately schedule the actual
  GE offer. Similarly recheck available coins/reserve immediately
  when funds change. Neither condition causes an invalid offer.
- Preserve the exact reason for item-ID/name lookup failures across
  their 60-second retry window, rather than overwriting it with
  a generic message. Keep rate limiting for genuine lookup failures
  and Wiki price problems.
- The banking controller now checks whether any inventory items
  actually need depositing before calling Deposit Inventory or
  Deposit All Except. An already prepared/empty inventory is a
  **no-op**, removing repeated bank clicks and the 1.2-second
  wait on every 600ms loadout tick.
- **Important setting:** a `Max GE spending` cap of 100 GP
  prevents purchasing a tool with a quoted total above 100 GP;
  the plugin must not silently exceed the limit. Increase the
  configured cap to enable the purchase. Unrelated offers in
  pre-existing GE slots remain untouched.

## Build

Source Loader loads this folder as one unit. For a compile-only build within
a matching Microbot-Hub checkout, build the plugin dependency set rather
than rebuilding the full client, e.g.:

```powershell
.\gradlew.bat build -PpluginList=KspF2pGatheringProfitPlugin
```

The source release repository does not include the full Microbot dependency
classpath. A local Microbot client test is required to validate live
movement, targeting, loot ownership, and banking.

### F2P gold jewellery

The Crafting processing targets include rings, necklaces, and unstrung amulets
in gold, sapphire, emerald, ruby, and diamond variants. The plugin takes the
matching reusable mould and gold bars, plus cut gems where applicable. These
recipes use Al Kharid's gold crafting interface. Stringing remains a separate
production method that uses a ball of wool. The 550 attempts/hour jewellery
rate is a planning estimate before measured travel and banking delays.

### F2P leather crafting

Crafting targets include leather gloves, boots, cowls, vambraces, bodies,
chaps, and hardleather bodies. Batch planning reserves a slot for a needle and
one for stacked thread. Estimates price thread at one spool per five items.
Funding and withdrawal calculations allow for the first spool to have only
one stitch left. Leather and hard leather are purchased or taken from bank
stock. Tanning is outside this production path.

### F2P anvil smithing

The Smithing processing targets include 22 bronze, iron, steel, mithril, adamant, and rune products
from the Varrock West anvil. The plugin budgets a hammer and the required
number of bars per product. The 450 attempts/hour rate is a planning estimate.
Bar smelting continues to use the furnace path.

### Wool spinning

Select Ball of wool in Crafting processing to spin wool at Lumbridge Castle.
The wheel is on the first floor above ground. The route banks one floor up.
Each batch takes up to 28 wool and yields one ball of wool per input.
The recipe uses an estimated rate of 950 attempts per hour.

### No-burn fish cooking

The Edgeville stove supports shrimps, anchovies, sardine, herring, trout, pike,
salmon, tuna, lobster, and swordfish. A recipe becomes eligible at its documented
no-burn level for a normal range, with the fire threshold used where the stove
does not reduce burns. The recipe's underlying game unlock remains separate.
Lower-level cooking with burns is outside these estimates. Banking uses
Edgeville, and the 1,000 attempts/hour figure is a planning estimate.

### Training objectives

Combined weights normalized GP/hour and XP/hour equally. Custom uses the GP
and XP weight settings. Existing Balanced selections retain their saved
weights. Profit only, Experience only, and the two priority presets also
remain available. Combat uses the same scoring engine as gathering and
processing, with the existing estimated XP model and supply restrictions.

## Objectives and overlay on dev

The six skill goals default to zero (disabled). A goal removes the skill from selection at the real level specified. Production checks again after depositing outputs, before restocking. It can finish the current inventory. A goal does not force AUTO to choose that skill.

Capital growth divides projected GP per hour by (1 + replacement cost of one production inventory / 100,000 GP). It counts owned materials at the current buy quote, excludes tools already owned and rejects unavailable costs. Gathering and combat use their existing GP projections. This is a ranking heuristic.

Observed coins include inventory and the last available bank snapshot, which can be stale or missing. A coin goal displays progress and can optionally protect that balance. Spendable coins reflect the larger of the fixed and percentage reserves and the spending cap. Estimated production margin uses observed outputs and estimated costs of attempts, including failed iron smelts. It excludes sale tax and is not realized profit. GE collections are shown separately.

Use the Overlay section to toggle financial, skill, production and activity details. Skill and capital settings keep their saved keys.

## Local GE collection history

Enable **Save GE history** under Grand Exchange Automation to record new collections. Local files in the RuneLite directory under `ksp-f2p-history/<unsigned account hash>.v2.csv` identify the account. Keep them private. Disabling the feature leaves existing files intact.

Existing v1 files remain read-only and contribute cash totals only. Trade rows contain a UUID, confirmation time in Unix milliseconds, BUY or SALE_RECEIPT, item ID, filled quantity, unfilled quantity, GP, pre-trade stock, offer consideration and a CRC32 checksum. Batch rows store recipe, attempts, outputs, thread consumed and starting quantities. Each recipe purchase is saved as soon as the slot clears and a refreshed bank plus inventory count confirms the exact increase. A later interruption preserves earlier verified fills. Sale receipts use observed coin increases and may include other simultaneous coin changes. No separate tax figure is inferred. The recorded totals cover verified events saved while enabled. Unverified GE activity still requires manual review.

With history enabled, a file ending in `.v2.csv.pending` holds one verified event or the most recent reconciled portion of an active batch. On restart the plugin checks the account filename, byte offset, preceding journal tail and SHA-256 digest. It appends only the missing bytes of a matching row. If the CSV already contains that row it clears the pending file without counting it twice. Keep both files together when backing up. Conflicts pause history. A failed trade write pauses GE activity for review. Storage must support atomic file replacement.

A recovered batch covers only the last saved counts. It does not resume a production click. A possible failed iron smelt is excluded from intermediate saves until the batch closes. Items changed between the last confirmed sample and a crash can leave a gap.

**Show tracked costs and margins** displays weighted-average inventory cost, matched sale margin by session, UTC day and lifetime, plus return on sold cost. A partial sale keeps the rounding remainder on the unsold units. A successful batch absorbs the input cost of failed attempts in that batch. Batches with no outputs consume stock without creating a sale. Matched margin excludes those write-offs, tools and unknown starting stock. It is not total account profit.

Only sales with tracked costs, matching starting quantities and observed receipts within 98–100% of reported consideration qualify. Unknown costs, stock mismatches and ambiguous receipts are excluded. Outside changes that leave the same quantity cannot be detected. Session figures reset when history is reopened.

If history pauses, stop the plugin, check the account and file permissions, and close other writers. Back up the file before moving a damaged journal aside and restarting. The plugin refuses to load corrupt or duplicate records and does not repair or overwrite them automatically.

## Production controls

- **Maximum processing restock** limits complete units per GE trip. Zero keeps the previous budget-based limit. A maximum below the minimum disables restocking.
- **Allow projected losses** defaults off. Negative projections require an XP-focused objective, XP-producing recipe, owned inputs, and positive hourly and session limits. The plugin checks the projected loss before starting the inventory and rounds the reservation up to whole GP. Interrupted inventories keep their reservation. The limits govern estimates, so changing prices and random failures can produce different actual results. Manual recipes also require a quote and obey loss restrictions.
- **Use observed production speed** defaults off. A cycle runs from one bank departure to the next for the same recipe. The rolling average gives each new sample 25% weight and ignores durations outside 5 seconds to 15 minutes. After three samples it can lower the projected score, reaching full weight at ten. An hour without samples restores baseline scoring. Measurements reset with the session unless Save GE history is enabled.

## Optional market screening

**Require market history** is off by default. When enabled it also applies to fixed recipes. The plugin queues one hourly output history lookup at a time through Microbot, at least five seconds apart. A failed request waits five minutes before retrying. Valid history refreshes after 30 minutes. AUTO may gather while prices load.

At least three unique hourly observations in the last day are required, with the newest no older than two hours. The projected output price uses the lower of the current quote and the average historical low price minus one standard deviation. A nonpositive result or zero low-price volume blocks selection. Missing interior hours count as zero volume. The estimated production score is constrained by observed low-price volume per hour. This is a market-wide upper bound, not a promise of sales or individual position in the GE queue. Price trend compares the earliest and latest usable samples.

## Development and validation

The [recipe catalog](RECIPES.md) lists the saved enum, required level, selection level, inputs, reusable tools, output, station, XP, modeled throughput and success probability for each supported recipe.

Run the following command from the repository root with Bash, a JDK 21 installation and local copies of both JARs.

```bash
bash kspf2pgatheringprofit/tests/validate-loader.sh /path/KSP_Source_Loader-v2.3.3.jar /path/microbot-2.6.74.jar
```

The check invokes the loader's own compiler in a temporary directory, verifies Java 11 class files, runs each standalone regression test, and compares the recipe catalog. Append `--update-catalog` after intentional recipe changes. The compiler settings are `-source 11 -target 11 -proc:none -encoding UTF-8`. A successful default Java 21 compilation alone can miss incompatible language syntax. Avoid newer Java collection APIs too.

The test does not start a client or place trades. Live verification still needs a logged-in F2P client. Check the first bank snapshot, a partial buy and sale, cancellation, delayed collection, item withdrawal after a noted sale, interruption during a batch, and station interactions with the camera facing away. Verify inventory and bank deltas before counting units. Restarting during an outstanding GE offer needs manual reconciliation.

## Dev build changes since PR 483

- Restored Source Loader 2.3.3 compilation and retained all 83 recipe names.
- Added skill goals, capital growth ranking, production and finance display controls.
- Added opt-in local GE history, estimated training loss limits and market history screening.
- Fixed camera handling for off-screen wheels and stoves and included failed iron attempts in estimated input cost.
- Added optional cycle-based estimates and repeatable loader checks.

See [dev release notes](CHANGELOG.md) for descriptor versions and validation scope.

With market screening enabled, production restocks also check Microbot's per-item four-hour trade limits. Each missing input can reduce the batch, including tools and thread. The plugin accounts for its own collected buy quantities over the preceding four hours in this session. With saved history enabled it also restores recent verified purchases. Manual purchases, unsaved fills and other plugins remain outside this count. If a limit is missing or too low for the minimum batch, automatic recipe selection skips that restock for five minutes. Already owned materials remain usable.

## Range baking

Bread, redberry pie, meat pie, apple pie, plain pizza and cake use the Edgeville stove. Default selection requires the ordinary range threshold in the [Cooking burn table](https://oldschool.runescape.wiki/w/Cooking/Burn_level). An unexpected burnt bake pauses new production by default. Turning off that option banks burnt items on the next deposit.

Bring prepared uncooked pizza or uncooked cake. These two inputs are never ordered. Cost estimates use pizza base, tomato and cheese, or flour, milk and egg. The cake tin returns, so a fresh cake batch reserves 14 spaces for tins. The existing-stock sale scan skips the six new baked foods. The plugin can still queue newly produced and deposited food for sale.

## Performance history

With **Save GE history**, the local journal also stores completed batch results and pace samples by recipe or gathering method and site. A gathering window includes at least a minute of sampled activity with positive yield. Banking and travel count toward elapsed time. Long scheduler gaps are excluded. No player name or movement trace is recorded.

**Use observed activity speed** adjusts gathering GP and XP projections and production scores after three samples. Automatic locations favor a measured faster site over a measured slower one. Unobserved sites keep their baseline, and older samples stop influencing selection after an hour. The production overlay can show historical attempts, successes and failures for the selected recipe.

## AUTO and capital choices

- **Configured** keeps the saved combat and processing toggles. **Gathering only** and **Processing only** override them when Skill is AUTO. **Skill goals only** considers the six supported skills with a configured, unfinished goal. A fixed skill stays independent of this scope.
- **Prioritize unfinished goals** ranks an eligible unfinished goal ahead of methods without a goal. The selected objective breaks ties within each group. The overlay estimates time remaining from skill-specific gains after one minute of session time.
- **Owned processing inputs only** disables processing purchases and automatic capital recovery. It does not turn off sales of generated outputs or supply purchases for unrelated activities.
- **Protect coin goal** adds the coin goal to the minimum balance calculation. **Reinvest per restock** limits each new plan to a percentage of the balance after reserves. The GP cap applies last. With 10,000 coins, a protected goal of 6,000, no larger reserve and 50% reinvestment, the limit is (10,000 − 6,000) × 50% = 2,000 GP before any lower cap.

## Cooking before the no-burn level

This option is disabled by default. It uses ordinary-range probabilities for shrimps, anchovies, sardine, herring, trout, pike, tuna, lobster, bread, meat pie, apple pie, plain pizza and cake. Swordfish uses the ordinary range chart. Salmon and redberry pie use the restricted estimate described below. Estimates use the real Cooking level, without boosts or special ranges. They reduce XP and saleable output while charging for every attempt. Expected burns are banked with zero projected sale value.

The interpolation in `RangeChance` fits ordinary-range points in the OSRS Wiki item charts, including [bread](https://oldschool.runescape.wiki/w/Bread), [plain pizza](https://oldschool.runescape.wiki/w/Plain_pizza), [trout](https://oldschool.runescape.wiki/w/Trout) and [lobster](https://oldschool.runescape.wiki/w/Lobster). It is a projection. Confirm observed yields in the client before using a narrow estimated margin.

## Interpreting market and cost statistics

**Est. unrealized** values tracked holdings at cached sell quotes after estimated tax and subtracts recorded cost. If any quote is missing or stale, the estimate is withheld. The overlay never requests a quote. **Matched GP/h** uses only matched sales since history opened and appears after one minute. **Failed batch costs** reports fully costed batches with no successful outputs separately.

With market history enabled, volume time is the time the whole market would need to trade one batch at its recent average rate. Acquisition uses missing input quantities and high-price volume. Sale uses expected output and low-price volume. These are optimistic market-wide estimates. They cannot predict an individual offer's position, fill time or price.

## Discord update for dev since PR 490

**KSP F2P Gathering Profit • testing build**

- 89 recipes, including bread, three pies, plain pizza and cake.
- Optional early cooking with level-based XP and profit projections for 13 foods.
- Account-specific inventory costs, partial sales, historical production results and gathering-site measurements.
- AUTO scopes, skill priority, coin protection, restock percentage and goal ETA.
- Existing saved settings retained. Local history, early cooking and adaptive ranking stay off by default.

Live validation is still required for station widgets, bank transfers, partial GE collections and restart recovery with an active offer.

## Interrupted GE offers

GE automation uses an exclusive account file under `ksp-f2p-history/<unsigned account hash>.offer` even with optional history off. It stores just the outstanding slot and a check byte. Use the same RuneLite directory when restarting. This cannot detect offers placed by older builds or on another computer.

After an interruption, open the GE, inspect the indicated slot and resolve the offer yourself. Leave the GE open with that slot empty for five seconds. The plugin then checks live bank balances before trading again. It never adopts the old order or books an inferred receipt. Interrupted transactions can leave gaps in costs and buy limits. If the file is corrupt, stop the plugin, verify all offers and balances, and move the damaged file aside. Close duplicate clients before restarting.

## Session comparisons

Enable **Save GE history**, **Record and show session trends** and **Show finance**. The first two options enable recording. The last controls display. Each minute of sampled activity updates the current session in a separate account file ending in `.sessions.v1`. Up to 30 sessions are kept. A session starts when recording opens. The last incomplete minute is omitted. A damaged summary file pauses comparisons independently of financial history.

Overall XP/h uses the change in client-wide experience divided by sampled time. It includes XP earned outside the selected skill. Gaps over 2.5 seconds are excluded from time. GE operations take precedence over banking and travel. Projected GP integrates the selected hourly estimate over sampled time. Matched GP includes only verifiable sales during the interval, which can include earlier stock. These figures measure different things.

Buy, sale and partial counts cover recorded collections across sessions. Gross less received sums differences between reported sale value and observed receipts within the supported 0–2% range for v2 rows. It cannot isolate tax from simultaneous coin changes.

When market screening is enabled, projected ingredient costs use the higher of the current quote and the historical high-price average plus one standard deviation. Missing input history or zero buy volume blocks that projection. This does not change order prices. A history lookup times out after 30 seconds.

Before collection, the controller checks completed quantities and buy consideration against the limit. Sale confirmation waits for at least 98% of reported consideration, rounded up. An increase above consideration pauses the controller. Check balances and the outstanding slot before restarting.

Show details expands the production rate comparison and the tracked cost breakdown. A holding combining purchased and produced stock is counted under purchased or mixed. Historical attempts per hour uses all valid sampled cycles. Recent speed and weight reflect the current sampling window.

Skill goals use real skill XP across Mining, Woodcutting, Fishing, Cooking, Crafting and Smithing. Skill goals only in AUTO distinguishes missing targets, finished targets and temporarily ineligible methods. Coin protection and reinvestment limits continue to apply separately.

## 0.0.43 testing notes

- **Tanning** requires explicitly selecting TAN_LEATHER or TAN_HARD_LEATHER under Crafting. Ellis in Al Kharid charges [1 or 3 GP per cowhide](https://oldschool.runescape.wiki/w/Money_making_guide/Tanning_cowhide). The controller reserves a coin slot, checks spendable funds, verifies fees against hide and output deltas, and includes fees in tracked costs. The 1,500 hides/h baseline is an estimate. Existing bank leather is excluded from automatic recovery scans.
- **Swordfish** uses the [ordinary range chart](https://oldschool.runescape.wiki/w/Swordfish) from level 45 to 80. The fitted 256-roll parameters are 31 and 311. The chart gives 157 successful rolls at level 45.
- **Early salmon and redberry pie** have no verified early-level curve here. The optional planning estimate interpolates from zero at level one to full success at the configured no-burn threshold, rounded down to a whole roll out of 256. After 20 reconciled attempts at one level for that food, the session estimate becomes (cooked + 1) / (attempts + 2). Samples update as inputs, outputs and burns reconcile. A level change excludes the interval across that change. Earlier and later verified attempts still count at their respective levels. Actual yields can differ. This requires a fixed recipe, Owned processing inputs only, and Cook before no-burn level. Automatic recipe selection and input purchasing remain excluded below the thresholds.
- **Restart recovery** restores confirmed purchases from the last four hours when saved history is available. The limit tracker excludes sales, unfilled quantities and in-session duplicates. Interrupted offers still need manual resolution. A gap longer than 2.5 seconds restarts empty-slot observation. The slot is checked again after the bank refresh. Unconfirmed trades are never inferred from stock alone.
