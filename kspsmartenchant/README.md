# KSP Smart Enchant v0.0.7

Profit-driven jewellery enchanting for Microbot 2.6.74 and KSP Source Loader 2.3.3. Its GE-local banking policy, bank-aware market selection, and working-capital cycle are based on KSP Smart Superheat v0.2.2.

## Quick start

1. Use the standard spellbook and at least 7 Magic. Start the plugin at the Grand Exchange, or let it walk to the GE.
2. Select **Automatic (best eligible)**, choose the priority, and maintain a usable cash reserve.
3. Supply some GE coins and, preferably, basic elemental staves (air, water, fire, and earth) in the bank. Equipped elemental/combination staves are recognized. Staff purchase is intentionally not automated.
4. Leave **Buy missing inputs** and **Auto-sell produced jewellery** enabled for continuous processing.
5. The plugin respects banked stock first, replenishes missing materials concurrently in separate free GE slots, collects the completed wave to the bank with the main GE Collect button, withdraws all paid rune stacks first, then uses Withdraw-All on unnoted jewellery, confirms actual item conversions, deposits, and sells noted outputs.

For a F2P account with 41 Magic, automatic mode considers sapphire and emerald amulets. It unlocks ruby at 49 and diamond at 57, with level checks at each market scan. It will wait rather than buy an unprofitable recipe by default.

Rune-first banking uses real Withdraw-All actions; an elemental staff removes its covered runes from the withdrawal list. If the inventory holds more jewellery than the runes support, the remaining jewellery returns to the bank after the confirmed casts. Noted sale stock uses Withdraw-All when the entire bank stack is intended for sale; exact-quantity withdrawal protects pre-existing stock when disabled.

## Recommended defaults

The following values apply to a new/reset configuration. An explicitly saved RuneLite setting is not overwritten by this update. Review the existing-output sale setting before starting.

| Setting | Default |
| --- | --- |
| Price source | CoPilot + Wiki fallback |
| Recipe selection | Automatic |
| Automatic priority | Balanced |
| Allow loss in fixed mode | Disabled |
| Process below-gate bank stock | Disabled |
| Minimum profit / item | 10 GP |
| Minimum ROI | 1% |
| Minimum projected GP/h | 0 |
| Buy markup / sell discount | 0% / 0% |
| Cash reserve | 10,000 GP |
| Maximum spend | 85% |
| Maximum / minimum restock items | 500 / 5 |
| Market recheck | 60 seconds |
| Maximum trade quote age | 30 minutes |
| GE offer timeout | 60 seconds |
| Buy missing inputs | Enabled |
| Auto-sell produced jewellery | Enabled |
| Also sell pre-existing outputs | Enabled |
| Bank whole inventory | Enabled |
| Equip basic banked elemental staff | Enabled |
| Active casting | Enabled |
| Estimated bank seconds | 5 |

For small bank balances, lower the restock cap and cash reserve manually. A restock is still limited by the actual available cash and the configured spending percentage.

## Supported catalogue

39 tradeable jewellery transformations (four F2P). All use the standard spellbook.

| Level | Gem(s) | Magic XP | Paid runes without equipment |
| --- | --- | --- | --- |
| 7 | Sapphire / opal | 17.5 | 1 cosmic, 1 water |
| 27 | Emerald / jade | 37 | 1 cosmic, 3 air |
| 49 | Ruby / topaz | 59 | 1 cosmic, 5 fire |
| 57 | Diamond | 67 | 1 cosmic, 10 earth |
| 68 | Dragonstone | 78 | 1 cosmic, 15 earth, 15 water |
| 87 | Onyx | 97 | 1 cosmic, 20 earth, 20 fire |
| 93 | Zenyte | 110 | 1 cosmic, 20 blood, 20 soul |

Rings, necklaces, strung amulets, and bracelets are included where their outputs are tradeable. Ruby necklaces/Digsite pendants are excluded because they produce a quest-gated untradeable item. Crossbow bolts, orbs, special quest items, and charged-variant recharge operations are outside this version's jewellery scope.

The four free-to-play transformations are amulets of magic, defence, strength and power. The ring of forging requires membership to enchant with the spell (the F2P NPC service is not used).

## Selection and safety

- **Profit:** maximise estimated GP/h.
- **Magic XP:** maximise estimated Magic XP/h among qualifying recipes.
- **Balanced (default):** rank on projected GP/h plus two GP per projected Magic XP/h. This is a ranking preference, not income.
- **Fixed:** enchant only the chosen output, subject to level and membership. Loss-making restocks remain blocked unless explicitly allowed.
- Owned bank stock is preferred when the replacement-cost margin qualifies. There is a separate opt-in for processing below-gate bank stock.
- Buy prices include configurable markup; sell quotes include discount and 2% GE tax (rounded down, capped at 5m). Individual high/low trade timestamps and snapshot age must be fresh.
- Replenishment uses deficit-aware budget calculations, a cash reserve, spending percentage, min/max restock size, and a fresh quote before submitting each offer. It does not blindly rebuy a full recipe if some supplies are already owned.
- Only a currently empty slot can be claimed. Each offer must match its expected direction, item, total quantity and price. On timeout the verified owned offer is modified in place, up to five times, with the price moving toward a fill. Buy modifications retain the cash reserve, remaining restock budget and profit gates; the restock planner leaves 5% headroom when the minimum batch is still affordable. If no safe reprice remains, the plugin may cancel only that offer, collect partial fills and replan. Other slots are intentionally left alone. The main Collect action is permitted only once every active offer in the wave is terminal and all nonempty slots are plugin-owned. If an unrelated offer is present, the plugin waits for you to clear it rather than collecting your other offers.
- Order progress resets the timeout. The plugin verifies the new price and unchanged item, direction and original quantity, and never blindly repeats a confirmation. Unconfirmed edits or changed offer identity stop for manual inspection. One buy order is placed for each missing item using available account slots (3 F2P, 8 members), without waiting for previous input orders to fill. When fewer slots are free than missing inputs, the remaining orders are queued for the next wave. Individual progress and timeouts are tracked independently. Partial fills from cancelled offers are collected with the rest of the wave and unused queued inputs are replanned. The plugin confirms that each collected slot is empty before accounting for it, so a partially completed main Collect cannot double-count or lose a pending order. If an offer submission cannot be verified, automation enters ERROR rather than submitting possible duplicate offers. Stop/restart only after inspecting the GE. Existing offers from previous sessions are not adopted.
- Outputs made in this session are automatically sold to release working capital. **Also sell pre-existing outputs** is enabled by default in v0.0.4 to recycle banked enchanted jewellery into working capital. Disable it if you want to protect existing stock. Fixed mode limits liquidation to the selected output. Sales may realize less than estimated if market prices move.
- Bank and GE interactions are restricted to nearby verified GE bankers/clerks, matching Smart Superheat's location policy.
- Active casting aims for the three-tick interval and counts observed transformations, not attempted clicks; passive casting follows the game's approximately seven-tick automatic enchanting.
- Shared KSP logout-break handling is included. Local mule integration, persistent transaction recovery across restarts, actual GE buy-limit accounting, rune pouch and consumable/charged rune-source optimization are not included in v0.0.4.

## Overlay

Current Magic level, actual Magic XP and XP/h, selected recipe, state/status, runtime, quote ROI, estimated profit per item and GP/h, projected Magic XP/h, confirmed items and observed rate, batch target, bank stock, cash at last bank scan, and GE-reported buy/sale cash amounts. Estimated profit uses the per-item quote at batch preparation, not a fully reconciled realized P/L ledger.

## Validation

- Compile only the plugin and real KSP break classes against Microbot 2.6.74.
- The Source Loader 2.3.3-compatible PluginConstants shim comes from the repository's descriptor audit.
- Run the regression harness with a full JDK:
  `bash kspsmartenchant/tests/validate.sh /path/to/microbot-2.6.74.jar`
- The harness verifies all 39 recipes, F2P unlocks, exact elemental staff effects, known level 5/6 Earth rune requirements (omitted by the bundled Microbot spell metadata), budget/deficit math, tax, multi-slot scheduling, global collection safeguards, and ownership fingerprinting.
- Live client click flows, offer placement and collection need an in-game smoke test; the API compile and pure regressions do not establish end-to-end live reliability.

## References

- Smart Superheat: `kspsmartsuperheat/` in this repository.
- [OSRS Wiki: Jewellery Enchantments](https://oldschool.runescape.wiki/w/Standard_spellbook#Jewellery_Enchantments)
- [Level 1](https://oldschool.runescape.wiki/w/Lvl-1_Enchant), [level 2](https://oldschool.runescape.wiki/w/Lvl-2_Enchant), [level 3](https://oldschool.runescape.wiki/w/Lvl-3_Enchant), [level 4](https://oldschool.runescape.wiki/w/Lvl-4_Enchant), [level 5](https://oldschool.runescape.wiki/w/Lvl-5_Enchant), [level 6](https://oldschool.runescape.wiki/w/Lvl-6_Enchant), [level 7](https://oldschool.runescape.wiki/w/Lvl-7_Enchant).

### GE market source

Smart Enchant prefers fresh, two-sided prices from the public Flipping Copilot stream through shared `KspGePrices`. The existing OSRS Wiki latest-price cache is the fallback. No session cookies or credentials are required. Individual trade-age settings, margins, budget limits and in-place offer ownership checks still apply.

In v0.0.5, estimated production margins and initial offers use the passive low/high sides of valid two-sided market quotes. Reprices are bounded by the opposite side and existing funded-plan and profit checks. Saved offsets remain respected.

### Reference prices

Select **GE Guide Prices** to calculate input and enchanted output costs using Jagex's cached GE guide prices, like the Wiki calculator; select **RuneLite Prices** for RuneLite's separate cached Wiki valuation. Both are estimates, not actual two-sided trades. The plugin deducts GE tax and pays only the runes not provided by equipped/owned eligible staves. The normal live-price default is unchanged. The overlay displays a best evaluated margin even when no recipe passes the gates; unavailable quotes and insufficient restock budget are shown separately.
