# KSP PvP Account Builder v1.0.0

A progression and navigation assistant for a low-combat Old School RuneScape account. It is separate from the existing KSP Account Builder and does not change it.

## Start

1. Enable **KSP PvP Account Builder** and open its sidebar.
2. Select **F2P** or **MEMBERS**. Members-only tasks also require a members world.
3. In plugin configuration, set Strength / Ranged / Magic targets, combat ceiling and carried-GP goal. Initial targets are 40/40/40, combat ceiling 40 and carried cash goal 10,000 GP; these are configurable defaults, not an optimal build claim.
4. Configure Microbot Shortest Path with **Avoid Wilderness** enabled and disable auto-retaliate in the combat panel. Stop any other active walker and combat automation.
5. Press **Select recommended task**, inspect its requirements, reward and instructions, then choose a destination and press **Travel to location**. The plugin will navigate using Microbot's built-in shortest-path walker; it does not mark a task complete when a route merely starts or finishes.
6. Perform the task yourself, or manually configure the suggested companion plugin. For quests, use Quest Helper or the linked guide. Completion and levels are read from the client rather than assumed. Do not start a second plugin while this plugin is routing.

## Progression

- 20 curated quests/miniquests with actual quest completion checks, known fixed XP, prerequisites and destinations. Includes Witch's Potion, Imp Catcher, X Marks the Spot, The Knight's Sword, Dwarf Cannon, Lost City, the Dorgeshuun chain, and Horror from the Deep.
- 14 training and noncombat requirement tasks: combat training in F2P/members, Mining, Crafting, Woodcutting, Thieving and Agility milestones. Requirements use real, unboosted levels (conservatively).
- Five money-maker options: GE ground loot, beer filling, flipping, alchemy and mining. These are suggestions, not profitability predictions. GE access, actual supplies, executable market prices, tax and account trade restrictions must be checked manually. The displayed GP target is explicitly carried coins, not bank wealth.
- Gear suggestions use real levels, including the 40 Strength rune warhammer, appropriate shortbows, no-Defence ranging armour, and the 60 Strength obsidian maul for members. The plugin does not change equipment.
- F2P and members filtering, live quest requirements, funding priority, target completion, excluded-quest list and destination selection.

## Protected XP policy

Only Strength, Ranged and Magic may be intentionally trained among combat skills; incidental HP XP from allowed combat is permitted. Noncombat skills can be trained for requirements and money making. Attack, Defence and Prayer are protected. The account's exact existing XP in these three skills is persisted once per authenticated RuneScape profile; a subsequent increase, corrupt baseline or missing account state stops and blocks this plugin's travel. Existing non-level-1 stats are not reset, and the baseline is not silently rewritten on restart. The monitor is not a game-wide XP blocker and cannot undo XP awarded by another plugin or manual action.

Waterfall Quest, Vampire Slayer, Death Plateau, Fight Arena, Dragon Slayer I, Nature Spirit, The Restless Ghost, Priest in Peril, and Animal Magnetism (unsafe prerequisite chain) are not in the recommended catalog. Scorpion Catcher is excluded because its 31 Prayer requirement is incompatible with a fresh 1-Prayer account. XP lamps must be manually assigned only to allowed skills.

A combat ceiling is a recommendation gate, not a hard in-game XP cap. Fixed quest reward checks use conservative whole-XP estimates and current Hitpoints, not future incidental HP or unknown combat XP. Manual actions can still exceed the configured target; stop training early if needed.

## Travel and scope

The plugin owns a single background route using the verified Microbot 2.6.74
`Rs2Walker.walkUntil(WorldPoint, int, BooleanSupplier)` API. It checks observed
position, including plane and radius, before showing arrival. A route is stopped
on explicit cancellation, logout, protected XP change, task becoming ineligible,
unsafe-world/Wilderness detection, changed account, changed mode, timeout or walker
failure. It does not intentionally start Wilderness travel or silently use another
plugin's route. It does not automatically fight, quest, acquire gear, bank, purchase
supplies, or launch other plugins; the listed locations are staging and selected
quest waypoints, not fully scripted quest routes. Incoming attacks and game
transports can still introduce risks; live pathing needs in-client testing.

## Development validation

Compiled against the authentic uploaded `microbot-2.6.74.jar` with Java 11 source and bytecode target (class version 55). The execution host exposes the Java 21 compiler module but not the Java 11 release symbol files, so the validation used `-source 11 -target 11`, not `--release 11`. Production source uses Java 11-era library APIs.

Regression harness: `tests/PvpBuilderRegression.java` covers the catalog safety allowlist, membership, quest/skill requirements, target checks, capital, persistent baseline encoding/detection, natural Hitpoints allowance, plane-aware arrival, single journey, cancellation and foreign walker ownership using a fake walker. It does not exercise the real game client or pathfinder.

With a full JDK and the matching Microbot jar, compile and run:

```bash
mkdir -p build
javac --release 11 -proc:none -cp microbot-2.6.74.jar -d build kspvpaccountbuilder/*.java kspvpaccountbuilder/tests/*.java
java -cp build:microbot-2.6.74.jar net.runelite.client.plugins.microbot.kspvpaccountbuilder.PvpBuilderRegression
```

On Windows use a semicolon instead of the colon in the Java classpath.

## References

- [Microbot Hub walker usage](https://github.com/chsami/Microbot-Hub/blob/2248ba1bd4cf4718beca1189e9671e029cb20b38/src/main/java/net/runelite/client/plugins/microbot/drofirecape/FcTzhaarRoute.java)
- [Microbot Hub debugging notes](https://github.com/chsami/Microbot-Hub/blob/2248ba1bd4cf4718beca1189e9671e029cb20b38/docs/PLUGIN_DEBUGGING_NOTES.md)
- [OSRS quest XP reward tables](https://oldschool.runescape.wiki/w/Quests/Experience_rewards)
- [The Lost Tribe](https://oldschool.runescape.wiki/w/The_Lost_Tribe), [Death to the Dorgeshuun](https://oldschool.runescape.wiki/w/Death_to_the_Dorgeshuun), [Horror from the Deep](https://oldschool.runescape.wiki/w/Horror_from_the_Deep)
- [F2P one-defence pure equipment](https://oldschool.runescape.wiki/w/One-defence_pure_(free-to-play)), [Rune warhammer](https://oldschool.runescape.wiki/w/Rune_warhammer)
- [High Level Alchemy](https://oldschool.runescape.wiki/w/High_Level_Alchemy)

Quest start coordinates were checked against relevant Quest Helper steps inside Microbot 2.6.74 when available. Training/shop waypoints are area staging points and not live traversability guarantees.
