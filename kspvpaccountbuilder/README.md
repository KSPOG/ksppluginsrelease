# KSP PvP Account Builder v1.1.7

A progression and navigation assistant for a low-combat Old School RuneScape account. It is separate from the existing KSP Account Builder and does not change it.

## Start

1. Enable **KSP PvP Account Builder** and open its sidebar.
2. Select **F2P** or **MEMBERS**. Members-only tasks also require a members world.
3. In plugin configuration, set Strength / Ranged / Magic targets, combat ceiling and total-GP goal. Initial targets are 40/40/40, combat ceiling 40 and combined cash goal 10,000 GP; these are configurable defaults, not an optimal build claim.
4. Configure Microbot Shortest Path with **Avoid Wilderness** enabled and disable auto-retaliate in the combat panel. Stop any other active walker and combat automation.
5. **Auto advance tasks** is enabled by default. The builder selects the current recommendation and navigates to its starting destination using Microbot's built-in shortest-path walker once the safety requirements are satisfied. It automatically advances after actual quest completion, target/milestone attainment, or a required supply change; arrival alone is not completion.
6. Perform manual tasks yourself, or manually configure the suggested companion plugin. For quests, use Quest Helper or the linked guide. Completion and levels are read from the client rather than assumed. Do not start another walker while the builder is routing. Close bank/GE/dialogue interfaces after completing their interaction so automatic travel can safely continue. With **KSP AIO Fighter v1.9.30** or later, the builder requests a cooperative stop of the active fighter when it needs exclusive travel, its own trainer, or an open XP reward. It waits for the fighter and any shared destination to release before walking. Older fighter versions must be stopped manually; the builder never disables or restarts another plugin.
7. The **Overview** tab shows the current task, destination, progression, route/trainer/lamp status, account stats and inventory/bank/combined budget. **Tasks** holds the task filter, requirements, instructions, waypoint selection, manual controls, Wiki and gear help. Automatic updates do not switch tabs, change the filter, scroll to the recommended task, or replace a selection while browsing Tasks. Click **View active task** to explicitly inspect the current task.
8. Uncheck **Auto advance tasks** to pause all automatic routing/training and use the manual task selection/travel controls. Re-enable it to resume or retry a failed path. Stop travel/trainer also pauses auto progression to prevent immediate restart.

## Membership sprint (self-funded)

For limited membership time, select **MEMBERS** and enable **Membership sprint**. It starts with the account's actual stats and inventory, not an assumed cash balance. It ignores the ordinary Strength/Ranged targets and combat-level ceiling, works toward 99 in both skills in balanced batches (10, 20, 40, 50, 60, 70, 80, 90, 99), and does not recommend Magic or optional quests/skilling during the sprint. It cannot predict how far the account will get before membership expires.

- If fresh and short on supplies, use Strength-only chicken training for food and saleable drops; collect cowhides/feathers if needed. If inventory plus bank coins or sellable loot can fund supplies, the route recommends a GE restock instead. With enough supplies, it does not chase a cash goal.
- Complete **Children of the Sun** (no skill or item requirements; no fixed XP), then travel to the Gemstone Crab staging point in Tlati Rainforest. Quest state is read from the client. If the quest state is unavailable, the route can recommend ordinary crabs or low-level training.
- Current carried inventory/equipment is checked for food and recognized compatible ammunition. Current RuneLite item-price estimates are used for bounded dart purchase suggestions, with a 20% reserve (minimum 100 GP if available). These are estimates, not guaranteed fills. The budget includes inventory coins plus coins in Microbot's last synchronized, account-specific bank mirror. The sidebar displays inventory, bank and combined totals. If the mirror has never synchronized, bank GP is shown as unknown and the sprint can recommend checking the bank before gathering funds. Open your bank to refresh its balance, especially after playing on another client. Withdraw needed GP before purchasing. Banked non-coin supplies are checked separately and can trigger a bank withdrawal task before shopping.
- Equip the right gear and manually select Rapid/Accurate Ranged or Aggressive Strength-only. Stop other combat plugins, travel to the crab, The automatic progression controller starts the correct crab trainer when the verified combat style, nearby crab/cave, food and recognized ammunition are available. With auto progression paused, press **Start crab training** on the desired crab task instead. The trainer checks the live weapon-style mapping, selects only the verified Gemstone Crab NPC ID, follows nearby verified Crawl-through cave objects, and attempts to eat supported inventory foods at low HP when the Eat action is available. It stops at the selected skill's next batch milestone, protected XP changes, disallowed styles, unsafe state, unrecognized ammo, low HP without usable food, or stalled XP. A stop prevents further plugin actions; it does not cancel already-issued attacks or guarantee disengagement. Eat/retreat manually if necessary.
- At each milestone, auto progression selects the next task and waits for the correct equipment and style; it starts the next eligible crab batch without a new click. If both tasks use the same verified nearby crab/cave, it skips a redundant journey. Manual quest completion, early funding, sales, purchases, equipping, gear upgrades and membership renewal remain the user's responsibility.

With Quest-priority guide enabled, quest prerequisites take precedence over the sprint route. Turn it off to prioritize maximum Strength and Ranged gains.

This mode does not estimate an exact expiry time or assume a specific XP/hour rate. Standard progression (including F2P) remains available when sprint is disabled.

## Quest-priority and shopping guide

- Enable **Quest-priority guide** in Overview, or select a quest and press **Follow quest requirements**. The latter pins that quest and enables automatic progression. The resolver follows known prerequisite quests, then missing real skill levels, then exact item requirements, before recommending travel to the quest. It checks actual completion rather than treating arrival as completion.
- Quest selection prioritizes useful access, nearby ready quests, shorter prerequisite chains and reduced combat exposure; it is a heuristic, not a globally optimized schedule. Turn off quest-priority mode to retain the faster membership combat sprint.
- The **Tasks** tab provides searchable quest browsing, status filters, individual requirements, stores/waypoints, XP and item checklists. Optional/unverified rewards and requirements remain visibly locked for review. The catalog uses metadata from the matching Microbot 2.6.74 Quest Helper, with 93 other clients' quest entries excluded and 22 entries held for manual review. A full safety guarantee for every quest or future game update is not available.
- The **Shop** tab recommends bank withdrawals and purchases using combined coins and owned items, priced with the client's item estimates and a 20% travel reserve. Active quest materials use exact known item IDs and quantities where available. Unknown/untradeable items and alternative requirements remain manual checks. Some materials can be acquired during a quest instead of purchased.
- The sale list scans bank and inventory for positively priced, GE-tradeable candidate stock, excludes equipped/recognized supplies, and sorts by estimated gross value. Review the list before selling; some drops may be needed for quests. Item value is never counted as coins. If the known materials are unaffordable, the guide recommends funding; if available stock could fund them it recommends selling/restocking. Purchases, withdrawals, selling and quest actions remain manual.
- Use **Walk to Quest Helper step** with the corresponding quest active in the actual Quest Helper. The bridge reads its currently defined world point only; it does not solve quest actions or navigate unknown/unsafe steps. Open Quest Helper or the linked guide for the full quest walkthrough. 
- Skill requirement steps are guidance, with verified destinations where available; not all skilling tasks are automated. Only the existing Gemstone Crab trainer performs combat. Protected XP rules are unchanged.

## Progression

- 107 catalogued quests/miniquests and subquests (21 original plus 86 added) with actual quest completion checks, known fixed XP, prerequisites and destinations. Includes Witch's Potion, Imp Catcher, X Marks the Spot, The Knight's Sword, Dwarf Cannon, Lost City, the Dorgeshuun chain, and Horror from the Deep.
- 17 training and noncombat requirement tasks: combat training in F2P/members, Mining, Crafting, Woodcutting, Thieving and Agility milestones. Requirements use real, unboosted levels (conservatively).
- Five regular money-maker options plus sprint funding/restocking: GE ground loot, beer filling, flipping, alchemy and mining. These are suggestions, not profitability predictions. GE access, actual supplies, executable market prices, tax and account trade restrictions must be checked manually. The GP target uses the combined coin balance (inventory and last synchronized bank); item value and GE cash are not included.
- Gear suggestions use real levels, including the 40 Strength rune warhammer, appropriate shortbows, no-Defence ranging armour, and the 60 Strength obsidian maul for members. The plugin does not change equipment.
- F2P and members filtering, live quest requirements, funding priority, target completion, excluded-quest list and destination selection.

## Protected XP policy

Only Strength, Ranged and Magic may be intentionally trained among combat skills; incidental HP XP from allowed combat is permitted. Noncombat skills can be trained for requirements and money making. Attack, Defence and Prayer are protected. The account's exact existing XP in these three skills is persisted once per authenticated RuneScape profile; a subsequent increase, corrupt baseline or missing account state stops and blocks this plugin's travel. Existing non-level-1 stats are not reset, and the baseline is not silently rewritten on restart. The monitor is not a game-wide XP blocker and cannot undo XP awarded by another plugin or manual action.

If Attack or Prayer XP alone was accidentally gained, **Accept Attack XP** or **Accept Prayer XP** appears beneath the protected XP status in Overview → Account. The confirmation shows the exact old and new XP, the actual level change, and the affected skill. The client thread rechecks the original profile, stored baseline and live XP before persisting only that accepted skill's XP. A stale confirmation, missing data, Defence XP change or simultaneous protected-skill gains are rejected. Further protected XP increases still stop the builder; existing XP and levels are not removed. Auto progression resumes if enabled.

## Preventive XP blocker

**Prevent protected XP** is enabled by default, including when Auto advance is paused. The client menu guard removes recognized unsafe operations from opened menus and consumes unsafe click events before their normal game action. Strength-only Aggressive, Ranging (Accurate/Rapid), and normal Magic Casting are allowed; Accurate melee, Controlled, Defensive, Longrange, defensive autocast and unverified styles are not. The weapon-style lookup follows the actual Microbot 2.6.74 Attack Styles mapping, including staff autocast variants. Auto-retaliate enabling and weapon wielding during an existing interaction are blocked conservatively.

The guard also blocks burying bones, scattering ashes, known prayer offering/ritual actions, reanimation/Prayer XP spells, known protected or direct-HP reward items and disallowed standard XP reward choices. It refuses to confirm unidentified standard XP rewards. Combat is refused with potentially passive Prayer XP equipment such as bonecrusher, ash sanctifier, ectoplasmator or an equipped bonecrusher necklace. Ordinary bone pickup, deposits/withdrawals, safe combat, banking, cooking and other noncombat requirements remain available. Last block reasons appear in Overview and rate-limited chat.

This is a best-effort client menu guard, not a server-side XP firewall. It cannot revoke already submitted actions, stop every ongoing combat hit, intercept direct packets/reflection actions that bypass the menu event, recognize every quest/dialogue reward, or guarantee protection from future content. Keep auto-retaliate disabled, use verified styles, stop unsafe companion plugins and retain the existing XP monitor. Defence and simultaneous XP changes retain the strict lock.

## Live bank and guided withdrawals

When the bank is open, the actual RuneLite bank item container takes precedence over the Microbot bank mirror. Its coins and stocks are read together and the last observed contents are retained only for the current authenticated profile; a mirror is used only before a live bank snapshot is available. The visible budget marks live versus last-synced balances. This avoids reading zero coins from an outdated mirror while the open bank shows a positive balance.

During the automatically selected bank-check task, with the bank open and no other walker/trainer active, the assistant uses visible bank-item operations to request recommended withdrawals one at a time, verifies the observed inventory increase, and stops on unconfirmed actions or unavailable rows. For custom Withdraw-X amounts it prompts the user to enter the exact quantity; it never types into arbitrary dialogs. It does not deposit items, equip gear, make GE trades, or sell items. When the task is satisfied it attempts to close the verified bank close control or asks the user to close the bank. If a widget or quantity cannot be verified it asks for manual completion rather than retrying endlessly.

## XP lamp handling

**Use XP lamps** is enabled by default when **Auto advance tasks** is on. The handler recognizes the genie lamp, Book of Knowledge, X Marks the Spot, Client of Kourend, A Kingdom Divided and the four ordinary Achievement Diary antique lamps. It opens supported selectable rewards from the visible inventory when neither travel nor combat is active, then uses the current RuneLite generated XP-reward interface IDs (including the post-Sailing layout). Sprint chooses its next Strength/Ranged milestone; normal mode can also choose Magic while checking the configured targets and combat ceiling. The handler requires a live skill-specific confirmation before committing XP and never auto-opens fixed-skill or unknown item IDs. An already-open standard XP reward interface of unknown origin can be handled in uncapped members sprint when the allowed option and matching confirmation are verified. No Attack, Defence, Prayer or Hitpoints lamp rewards are selected.

The handler does not solve random events or acquire lamps. If an unknown variant, hidden inventory tab, missing skill option, or unrecognized confirmation prevents automation, read the status and finish manually with an allowed skill. No generic confirmation is issued. A reward interface is not treated as actual XP until client XP is observed; no repeated confirmation clicks are sent.

Waterfall Quest, Vampire Slayer, Death Plateau, Fight Arena, Dragon Slayer I, Nature Spirit, The Restless Ghost, Priest in Peril, and Animal Magnetism (unsafe prerequisite chain) are not in the recommended catalog. Scorpion Catcher is excluded because its 31 Prayer requirement is incompatible with a fresh 1-Prayer account. XP lamps must be manually assigned only to allowed skills.

A combat ceiling is a recommendation gate, not a hard in-game XP cap. Fixed quest reward checks use conservative whole-XP estimates and current Hitpoints, not future incidental HP or unknown combat XP. Manual actions can still exceed the configured target; stop training early if needed.

## Travel and scope

The plugin owns a single background route using the verified Microbot 2.6.74
`Rs2Walker.walkUntil(WorldPoint, int, BooleanSupplier)` API. It checks observed
position, including plane and radius, before showing arrival. A route is stopped
on explicit cancellation, logout, protected XP change, task becoming ineligible,
unsafe-world/Wilderness detection, changed account, changed mode, or prolonged lack
of movement. Intermediate or temporarily absent core targets do not interrupt a
live route. A returned route without arrival can retry up to three times (four total
attempts) after a three-second delay, only when no other walker target exists. A
75-second no-movement watchdog and 15-minute total journey limit bound recovery.
Arrival normally completes by signalling the walk predicate rather than interrupting
the thread; named cancellations clear only a matching live target. Valid in-flight
tasks are retained despite transient recommendation changes. The builder does not
intentionally start Wilderness travel or silently use another plugin's route. Only the explicitly armed sprint crab trainer performs combat; the plugin does not automatically quest, acquire gear, open a bank, purchase
supplies, or launch other plugins; the listed locations are staging and selected
quest waypoints, not fully scripted quest routes. Incoming attacks and game
transports can still introduce risks; live pathing needs in-client testing.

## Development validation

Compiled against the authentic uploaded `microbot-2.6.74.jar` with Java 11 source and bytecode target (class version 55). The execution host exposes the Java 21 compiler module but not the Java 11 release symbol files, so the validation used `-source 11 -target 11`, not `--release 11`. Production source uses Java 11-era library APIs.

Regression harness: `tests/PvpBuilderRegression.java` covers the catalog safety allowlist, membership, quest/skill requirements, target checks, capital, persistent baseline encoding/detection, natural Hitpoints allowance, plane-aware arrival, single journey, cancellation and foreign walker ownership using a fake walker. Sprint tests cover self-funding, supply estimates, target overrides, milestone recommendations, protected XP restrictions and the trainer style/action allowlists. Bank-budget tests cover combined balances, deposit/withdraw invariance, unknown and empty bank states, large balances, and bank-funded recommendations. Auto-progression tests exercise initial selection, safety gates, duplicate-route prevention, arrival versus completion, starter/quest completion, bank/GE interface waiting, crab skill and batch transitions, style checks, pauses and explicit route retries. Prayer acknowledgement tests cover exact profile-bound acceptance, protected-stat preservation, stale confirmations, malformed baselines and subsequent XP locks. Lamp tests cover supported IDs, skill thresholds, priorities, reward eligibility and a fake widget dialogue flow including mismatched/generic confirmation rejection. Additional regression cases verify route hand-off gates, in-flight recommendation stability, intermediate/null targets, normal arrival without interruption, bounded recovery, and Swing viewport/tab/selection preservation. The companion module was also compiled against the same jar with local equivalents for its pre-existing Lombok logger and PluginConstants descriptor references (not changes to the committed source). Neither check exercises the live game or hot-loading process.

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
- [Microbot Hub Gemstone Crab path and entity IDs](https://github.com/chsami/Microbot-Hub/blob/2248ba1bd4cf4718beca1189e9671e029cb20b38/src/main/java/net/runelite/client/plugins/microbot/GemCrabKiller/GemCrabKillerScript.java)
- [Children of the Sun](https://oldschool.runescape.wiki/w/Children_of_the_Sun), [Gemstone Crab](https://oldschool.runescape.wiki/w/Gemstone_Crab), [Darts](https://oldschool.runescape.wiki/w/Dart)
- [Genie lamp](https://oldschool.runescape.wiki/w/Lamp), [Book of Knowledge](https://oldschool.runescape.wiki/w/Book_of_knowledge), [X Marks the Spot antique lamp](https://oldschool.runescape.wiki/w/Antique_lamp_(X_Marks_the_Spot)), [Client of Kourend antique lamp](https://oldschool.runescape.wiki/w/Antique_lamp_(Client_of_Kourend)), [Antique lamps](https://oldschool.runescape.wiki/w/Antique_lamp)
- [OSRS quest XP reward tables](https://oldschool.runescape.wiki/w/Quests/Experience_rewards)
- [The Lost Tribe](https://oldschool.runescape.wiki/w/The_Lost_Tribe), [Death to the Dorgeshuun](https://oldschool.runescape.wiki/w/Death_to_the_Dorgeshuun), [Horror from the Deep](https://oldschool.runescape.wiki/w/Horror_from_the_Deep)
- [F2P one-defence pure equipment](https://oldschool.runescape.wiki/w/One-defence_pure_(free-to-play)), [Rune warhammer](https://oldschool.runescape.wiki/w/Rune_warhammer)
- [High Level Alchemy](https://oldschool.runescape.wiki/w/High_Level_Alchemy)

Quest start coordinates were checked against relevant Quest Helper steps inside Microbot 2.6.74 when available. Training/shop waypoints are area staging points and not live traversability guarantees.
