# KSP GE Looter v0.1.28

## v0.1.28 — Priority Mode active-plugin handoff

- When eligible loot is detected, Priority Mode retains the shared Microbot script pause throughout looting and inventory banking.
- Tracks running plugin scripts and attempts their exposed cooperative `pause()` / `resume()` lifecycle methods, without disabling plugins or discarding their state.
- Restores only script instances that the looter explicitly paused; pre-existing pauses are not released.
- Reasserts the owned shared pause if an independently started plugin clears the global Microbot flag.
- Keeps the short handoff grace period for in-flight bank and GE actions.
- Releases Priority takeover once no eligible loot remains or Priority Mode is disabled, on logout, or during shutdown.
- The per-script lifecycle methods are optional and vary by Microbot version. Plugins that do not expose them must cooperate with `Microbot.pauseAllScripts` in their automation loops; non-cooperating schedulers cannot be safely suspended without a new client-level API.
- Live multi-plugin behavior still requires testing against the actual loaded client.

## v0.1.25 — Model-independent ground-item interaction

The previous implementation used `Perspective.getCanvasTilePoly(...)` and
`Microbot.getMouse().click(centerX, centerY)`, which clicked a *tile center*,
not necessarily the item. On crowded GE tiles that physical click can miss
the intended ground item.

This release uses the tested Microbot `Rs2TileItemModel.pickup()` API to
dispatch the exact `Take` menu option for the selected item ID and scene
coordinates. The existing loot validation and inventory/despawn confirmation
remain responsible for deciding whether the pickup actually succeeded.

**Scope:** This is the GE Looter interaction helper only. It does not change
AIO Fighter, Microbot global mouse behavior, area restrictions, or user
spam-click settings. Full Source Loader compilation and live in-game pickup
reliability still require testing.

## v0.1.26 — Camera turns only for off-screen items

- Before issuing the native item-specific `Take` action, check the selected
  ground item's local tile using Microbot's `Rs2Camera.isTileOnScreen`.
- **Already visible:** retain the current camera angle and take immediately.
- **Not visible:** turn to the item's tile using `Rs2Camera.turnTo`,
  wait up to 700 ms for the view to settle, then issue the real `Take`
  menu action using `Rs2TileItemModel.pickup()`.
- Do not require a successful visibility check after turning: menu-action
  dispatch supports items farther away. If the item despawns during the
  camera turn, skip dispatch.
- The existing strict GE looting area and collision guard, item ownership
  checks, configurable click repetitions, and inventory/despawn confirmation
  are unchanged.

## Features

- Configurable minimum **total Grand Exchange value** for ground-item stacks.
- Uses Microbot's native `Rs2TileItemModel.pickup()` for RuneLite's actual ground-item **Take** action (item ID + scene tile + world-view ID), rather than mouse-clicking the tile center. This avoids missed clicks when models are small, overlapping, moving under the cursor, or projected to an obstructed pixel.
- Retains configurable Take attempts/delay, eligibility and collision/area guards, Priority Mode, and confirmation from inventory changes/item disappearance. A dispatched Take menu action is **not** counted as successfully looted until the client confirms it.
- Clears a pre-existing context menu before invoking Take and refuses to act while a spell/item widget remains selected, preventing a `WIDGET_TARGET_ON_GROUND_ITEM` action instead of pickup.
- Hard perimeter guard using the exact coordinates supplied for the Grand Exchange area.
- When no eligible loot remains, returns to the waiting area spanning X 3161–3167 and Y 3486–3493 on plane 0. It picks a random reachable tile for each return, stops issuing return clicks anywhere inside the area, and keeps scanning for loot. It pauses the return after three walk requests without getting closer.
- Optional **Priority Mode**:
  - Watches for ground items meeting the configured GE-value threshold.
  - When qualifying loot appears, temporarily pauses other Microbot scripts without restarting them.
  - The looter remains active while it owns that pause, including while creating inventory space.
  - As soon as no qualifying ground loot remains, it releases only the pause it created and hands control back.
  - If scripts were already paused before the looter tried to take priority, it does not claim ownership and will not unpause that external pause.
- Optional High Level Alchemy:
  - With **Staff of fire** equipped: item HA value must be greater than **1 Nature rune**.
  - Without **Staff of fire** equipped: item HA value must be greater than **1 Nature rune + 5 Fire runes**.
  - Requires Magic level 55 and the required runes in inventory.
- Full inventory:
  - High Alchs an eligible item first when High Alch is enabled.
  - If no actionable High Alch exists, opens the GE bank and deposits the loot.
  - With **Staff of fire** equipped, it keeps **Nature runes only**.
  - Without **Staff of fire**, it keeps **Nature runes + Fire runes only**.
  - Every other rune type is deposited.
- No generic `walkToBank()` call is used. Banking is attempted from inside the guarded GE area only.

## Overlay

The expanded session overlay shows:

- Current status and whether the player is inside the protected GE area.
- Runtime.
- Priority Mode state, takeover state, and whether the looter owns the shared script pause.
- Current loot target and its total GE value.
- Configured minimum GE value.
- Spam-click count and delay.
- Inventory slots used.
- Confirmed loot quantity.
- Confirmed total GE value looted and GE value per hour.
- High Alch enabled/disabled state.
- Exact Staff of fire equipped state.
- Nature/Fire rune inventory quantities and live GE prices.
- Current High Alch rune cost.
- Number of successful High Alchs.
- Total High Alch value.
- Total High Alch rune margin and margin per hour.

Loot statistics are recorded from confirmed inventory quantity increases after a loot interaction rather than simply counting occupied inventory slots.

## Troubleshooting logs

Search the client log for `GE Looter`. It records the effective settings at startup, why the script is waiting, why ground items did not qualify, the outcome of Take attempts, and return-walk requests, arrival, or lack of progress. Routine empty scans and successful Take results are sampled to keep the log readable.

## Source layout

Place the `KSPGELooter` folder alongside your other KSP source folders, for example:

`Sources/KSPGELooter/`

For a direct Microbot-Hub source integration, move the Java files into:

`src/main/java/net/runelite/client/plugins/microbot/kspgelooter/`

## Config defaults

- Minimum GE Value: `1000`
- Return Delay (seconds): `0` (range `0–300`). The looter keeps scanning during the wait and starts a fresh countdown after eligible loot appears.
- Priority Mode: `true`
- High Alch: `false`
- Clicks Per Item: `5`
- Click Delay: `70 ms` (range `1–250 ms` between repeated Take attempts)
- Do Breaks: `true`. Set it to `false` to disable GE Looter’s randomized logouts. Starting GE Looter turns off the standalone Microbot BreakHandler and BreakHandler V2 so its own setting controls scheduling.

## Notes

The supplied perimeter is represented with RuneLite `WorldPoint` values. The polygon also explicitly includes each supplied perimeter tile so edge points are not rejected by `Polygon.contains()`.

The looter gives ground loot priority while inventory space exists. High Alchemy runs when the inventory is full or when there is currently no qualifying ground loot, reducing the chance of missing valuable drops.

## Priority Mode behavior

Microbot currently exposes `Microbot.pauseAllScripts` as the shared script-level pause gate. KSP GE Looter uses that gate transactionally: it only resumes it when the looter itself successfully changed the flag from running to paused. This preserves the running script's state instead of disabling/restarting its plugin.

When Priority Mode is enabled, idle High Alchemy is intentionally suppressed after the last qualifying ground item disappears so control is returned immediately to the interrupted script. High Alchemy can still be used during an active loot takeover when inventory space must be created.
