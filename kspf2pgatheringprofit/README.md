# KSP F2P Gathering Profit v0.0.8

Profit-oriented F2P skilling **and combat** for `KSPOG/ksppluginsrelease`.

## Modes

The existing Skill selector now includes `COMBAT` alongside `AUTO`, `MINING`,
`WOODCUTTING`, and `FISHING`. **AUTO remains the original gathering-only
mode**, to avoid unexpectedly initiating combat on a skiller account.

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

`Combat style` is `MELEE` or `RANGED`. With **Prepare combat weapon**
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
It does **not**
buy supplies on the Grand Exchange; stock the bank first.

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

## Existing gathering methods

Mining: Copper, Tin, Iron, Coal, Mithril, Adamantite, Runite.

Woodcutting: Trees, Oak, Willow, Yew.

Fishing: Shrimps/Anchovies, Trout/Salmon, Lobster, Tuna/Swordfish.

Original gathering progression, world hopping, tools, banking and Karamja
ferries are unchanged by `Skill = COMBAT`.

## Sources

- [OSRS Wiki F2P money making](https://oldschool.runescape.wiki/w/Money_making_guide/Free-to-play)
- [F2P melee training / recommended equipment](https://oldschool.runescape.wiki/w/Free-to-play_Melee_training)
- [F2P Ranged training](https://oldschool.runescape.wiki/w/Free-to-play_Ranged_training)
- [Corsair Cove Dungeon access](https://oldschool.runescape.wiki/w/Corsair_Cove_Dungeon)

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
