# KSP PvP XP Guard v1.2.1

The former **KSP PvP Account Builder** is now a standalone preventive XP guard for F2P and members pure accounts. Its source folder, plugin class and config group are unchanged for Source Loader compatibility. The displayed plugin name is `[KSP] PvP XP Guard`.

## Use

1. Enable the plugin. Protection is active whenever the plugin is enabled and logged in; no guide, mode, start button or baseline acknowledgement is required.
2. Open the shield sidebar to view your combat style, auto-retaliate state, exact protected XP and blocked-click reasons.
3. For Strength use an **Aggressive** style; for Ranged use **Accurate/Rapid** styles that map to Ranging; for Magic use normal spellcasting/autocast. Never use melee Accurate, Controlled, Defensive, Longrange or defensive autocast.
4. You may enable auto-retaliate for Gemstone Crab or ordinary combat only after a safe style and the absence of known passive Prayer XP equipment have been verified. Turn it off and stop combat before changing or removing weapons; check the new style before re-enabling it. A stricter config option disables auto-retaliate entirely. Turning it off is always permitted.
5. XP lamps: choose Strength, Ranged or Magic. The guard blocks protected/noncombat choices and unverified confirmations in the standard XP reward interface. Known selectable lamps can be opened manually; unreviewed reward-like lamps/tomes are conservatively blocked rather than risk fixed XP. The guard does not automatically use lamps.
6. If protected XP has already increased, inspect the exact changes in the sidebar and optionally click **Acknowledge XP changes**. The confirmation shows old/new XP, then rechecks the account, exact stored baseline and live XP before recording them. This cannot remove XP, and it never disables protection or permits a previously blocked action. The existing per-profile Attack/Defence/Prayer baseline is preserved from v1.1.9, including gains made before the upgrade.

## Optional progress tracker (v1.2.2)

The standalone `tracker/KSP-PvP-Progress-Tracker.html` works offline with editable stats, deadline, automatic milestones, checklists, notes and a shopping budget. Changes save in browser-local storage; export JSON backups before switching browsers, moving a file, or clearing site data. The default stats and GP are editable example values, not live data. The deadline is interpreted in the browser's local timezone and is not fetched from the membership account.

For live tracking, click **Open progress tracker** in the XP Guard sidebar. The plugin starts an optional read-only HTTP service bound to `127.0.0.1:8768`, serves the same HTML, and opens it in your default browser with a random per-service session token in the URL fragment. It automatically polls actual Strength, Ranged, Magic, Hitpoints, Attack, Defence, Prayer (real levels and exact XP), Children of the Sun quest completion, inventory coins, last observed banked coins and guard status. All valid real skill levels and exact XP are also included, including non-combat skills. Inventory, equipment and bank contents are synchronized as exact item IDs, names, aggregated quantities, noted status and GE-tradeability (unknown when metadata cannot be resolved). Open the bank once per tracker session to refresh the bank observation; the last observed contents and timestamp remain available when the bank closes. Unknown container data is distinct from an observed empty container. Bank caches are reset on profile change or logout; the browser retains the last same-account snapshot, visibly marked as cached. Search by name or ID, switch container, or filter GE-tradeable items in Account items. The shopping estimate uses exact-name stock from the current connected observation (including noted stock that must be unnoted before use); it never buys, equips or marks manual checkboxes automatically. Generic descriptions such as Cooked food do not guess which items count. Prices remain manual, and stock from an earlier bank visit can be stale. The HTML does not assume the bank balance was verified if the plugin has not seen the bank. The plugin records a random, profile-specific UUID to prevent different accounts from accidentally overwriting a saved run; switching accounts pauses sync until the user exports and resets or imports a matching backup. No username, actual profile key or credentials are exposed. A members-world flag is not an entitlement/expiry measurement.

The page is same-origin only; no CORS, remote connections, write endpoints or game commands. Snapshot requests require an Authorization header; the pairing token is not stored in backups. The service is opt-in (not started on plugin enable), and **Stop local tracker** or unloading the plugin removes the service and its session token. If port 8768 is occupied or the Java runtime lacks `jdk.httpserver`, the guard remains usable and manual HTML is the fallback. The page served by the plugin and the downloaded `file:` page have separate browser storage origins. Export the backup from the manual page and import it into the plugin page to transfer progress. No automatic checkmark is issued for travel, shopping or unknown quest steps.

## Policy

| Allowed | Blocked when recognized |
| --- | --- |
| Strength, Ranged, normal Magic attacks | Attack, Defence or mixed/unknown combat styles |
| Natural combat Hitpoints XP | Direct selectable Hitpoints XP rewards |
| Safe auto-retaliate (default) | Unsafe auto-retaliate enabling, weapon changes while interacting or retaliation is on |
| Picking up, banking, selling bones and ashes | Burying bones, scattering ashes, ritual offerings, sacrifices, reanimation and Prayer XP spells |
| Eating, drinking potions, ordinary banking and movement | Combat while known passive Prayer XP items are carried/equipped (bonecrusher, bonecrusher necklace, ectoplasmator, ash sanctifier) |
| Ordinary noncombat training and quest actions | Explicit protected/dialogue reward choices, known protected or unverified reward items, unsafe standard lamp choices and confirmations |

Normal noncombat training remains allowed, consistent with the earlier build policy; noncombat *selectable lamp rewards* are blocked. The guard does not change player stats, banking, gear, routes, quest state, or combat settings on its own. It does not start, stop, or configure any other plugin.

### Settings

- **Hide unsafe menu options** (default on): remove known unsafe operations from opened right-click menus, without changing left-click menu priorities. Final menu-click protection is always active even if hiding is disabled. A completely unsafe menu is never restored as a fallback.
- **Allow safe auto-retaliate** (default on): allow retaliation only after checking the style and known passive Prayer XP items. The safety checks still apply to attacks. Disable for a stricter policy.
- **Chat warnings** (default on): rate-limited blocked-click chat messages and notices for protected XP increases. Sidebar incident warnings and click protection remain active with chat disabled.

The legacy `preventProtectedXp` setting no longer disables the guard. Disable the entire plugin if you wish to remove protection.

## Scope and limitations

This is a best-effort client menu guard, **not a server-side XP firewall**. It consumes recognized hazardous `MenuOptionClicked` events and filters opened menus. The exact style lookup uses the matching Microbot 2.6.74 weapon-type enum, including legacy staff mappings and defensive-casting varbit. It also checks item inventory actions rather than relying solely on display text, plus the named game interface IDs for combat controls, Prayer spells and XP reward selection.

It cannot intercept direct packets, reflection or other plugin actions bypassing menu events; cancel attacks already submitted to the server; prevent unavoidable or unknown quest completion rewards, every custom dialogue/XP interface, or future content. It does not automatically turn off retaliation or move the player if another plugin bypasses the guard. Always stop ongoing combat and disable retaliation if the sidebar reports a risk. Review quest rewards beforehand, especially Waterfall Quest, Vampire Slayer, Dragon Slayer I, Nature Spirit and Priest in Peril. Natural combat HP is permitted; unknown direct HP rewards cannot be universally distinguished from normal XP changes.

The monitor records exact Attack/Defence/Prayer XP on each authenticated profile; it does not rewrite a corrupt or mismatched baseline. Acknowledge only existing changes you intentionally accept. There is no travel or gameplay lock; the prevention layer remains active regardless of an incident or missing baseline.

## Removed from the previous builder

All roadmap, quest catalog, shortest-path, training, auto-advance, bank assistance, GE/funding/shopping recommendations, and automatic lamp use have been removed, including their source files and configuration options. The new sidebar is solely for XP protection and incidents. No calls to walker, banking actions, GE, trainer or game-action APIs remain. The optional tracker observes the live bank container but does not open or modify it.

## Development validation

Compile Java 11 source/bytecode against the authentic Microbot 2.6.74 client jar. The host provides the Java 21 compiler module, not Java 11 release symbols, so use `-source 11 -target 11` in this environment. With a full JDK:

```bash
mkdir -p build/guard
javac -source 11 -target 11 -proc:none -cp microbot-2.6.74.jar -d build/guard \
  kspvpaccountbuilder/*.java kspvpaccountbuilder/tests/*.java
java -Djava.awt.headless=true -cp build/guard:microbot-2.6.74.jar \
  net.runelite.client.plugins.microbot.kspvpaccountbuilder.PvpBuilderRegression
```

The regression harness covers protected/allowed combat styles, manual/defensive spell casting, retaliation, weapon swaps, passive Prayer equipment, renamed actions, bone/ash/ritual actions, known and unverified rewards, exact confirmation, ordinary actions, all-unsafe-menu handling, saved baseline migration, account-bound acknowledgement, and sidebar construction. It does not exercise a live game session or actual Source Loader hot reload.

### Tracker validation and maintenance

The embedded page is generated from the standalone file so the source loader does not need to copy assets. After changing the HTML, run `python3 kspvpaccountbuilder/tracker/embed_tracker.py` and the following checks after compiling as above:

```bash
java -Djava.awt.headless=true -cp build/guard:microbot-2.6.74.jar \
  net.runelite.client.plugins.microbot.kspvpaccountbuilder.PvpTrackerRegression
node kspvpaccountbuilder/tracker/tests/progress-state.test.cjs
```

The Java bridge regression checks exact embedded bytes, real loopback requests, authorization, origin and Host validation, stale/logout snapshot handling, item aggregation/metadata, unobserved vs empty bank caching and reset, no cross-origin grants and rejection of write requests. The browser-independent Node test runs the page script with a simulated DOM, checking state persistence, milestone and budget updates, backups, authenticated live polling, all skills, item search/location/GE filters, stock-aware shopping estimates, cached/empty bank handling and account-switch refusal. Full Chromium visual and live Microbot runtime validation remain outstanding.
