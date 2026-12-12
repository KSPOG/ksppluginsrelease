# KSP GE Flipper (Microbot)

This folder contains the Microbot-native GE Flipper source from the provided `geflipper.zip` (originally v1.0.5), integrated on the `dev` branch. The KSP fork declares **v1.2.85** to distinguish its plugin release from the separate Microbot-Hub GE Flipper. The original fork started as a version-label change; it does **not** import the upstream v1.2.x implementation.

The plugin follows Flipping Copilot's live RuneLite overlay highlights, resolves GE widgets, and uses Microbot APIs for clicks, banking, input, and actions. Flipping Copilot must be installed and enabled separately.

## Price and quantity input

The follower now detects the native GE **Set a price** and **How many do you wish/want to buy/sell?** chatbox prompts while the offer editor is open and sends `VK_E` once for each opened prompt. It does not send this shortcut for unrelated chatbox input. If Copilot also exposes a `Copilot price:` or `Copilot quantity:` numeric value while the prompt remains open, the existing `Rs2GrandExchange.setChatboxValue(...)` + `Rs2Keyboard.enter()` path remains available as a fallback. Live key dispatch and dialogue transitions still require verification in the client.

## Diagnostic logging

`FlipperScript` reports step transitions and bounded 2-second heartbeats; action dispatch and outcome; chatbox price/quantity values; Enter submission; and whether the numeric prompt closed. For price-entry issues, share a client log containing `GE Flipper step` and `GE Flipper price/quantity` messages.

## Installation and verification

Source loader: select `dev`. For a normal Microbot source checkout, place these Java files in `runelite-client/src/main/java/net/runelite/client/plugins/microbot/geflipper/` and compile with `./gradlew clean build -PpluginList=FlipperPlugin` according to the supplied plugin README.

Compilation and live operation are not yet verified. The initial source does not have a public Flipping Copilot automation API; its overlay reader uses a private overlay-field adapter and may need compatibility work for newer Copilot builds.

Version 1.2.84 also detects visible Copilot shortcut instructions and native GE input labels independently of MESLAYERMODE, preventing repeated price-button clicks when the dialogue is already visible.

## Session overlay (1.2.85)
Enabled by default; disable via Show overlay. Tracks observed GE fills while enabled, FIFO matched gross margin (before any unverified GE tax adjustment), runtime, hourly margin after one minute, and trade quantities. Existing fills at startup are baselined; sales without observed cost basis are excluded from profit and displayed separately. Session data resets on restart/account change, and includes manually placed GE offers observed during the session. Slot replacements between samples may be missed; figures are not a persistent account ledger.
