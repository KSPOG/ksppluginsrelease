# KSP Bank Seller v0.0.1

Automatic liquidation of eligible Grand Exchange items from the bank using the same public Flipping Copilot market feed as KSP Price Suggestor. Supports regular members and free-to-play worlds (including skill-total worlds). Special/PvP worlds, unsafe locations and unverified client state are refused.

## Start

1. Start at the Grand Exchange, unlock the bank if necessary, and leave at least one free inventory space.
2. Enable KSP Bank Seller in Microbot 2.6.74 or compatible later clients.
3. Review **Protected items**, **Keep per item**, minimum price, and maximum batch. Empty protections and zero reserve mean **all eligible bank assets may be sold**.
4. Enable **Copilot public data** only when permitted to access the service. Enable **Automatically sell bank items** to begin.
5. Disable automatic selling or the plugin to stop new actions. Do not manually edit inventory or GE offers while the plugin controls them.

The plugin selects eligible stock by highest batch value, verifies bank freshness, withdraws as notes when a linked note is verified, checks the exact bank and inventory deltas, opens the GE, verifies the sell widget/item ID/slot, sets and checks quantity and price, submits, waits for completion, collects its own offer to the bank, and repeats. Non-stackable unnotable items are limited to free spaces. It does not withdraw or sell coins, platinum tokens, placeholders, items without both positive tradeability flags (including `ItemComposition.isGeTradeable()`), members items on F2P, protected items, or items without fresh exact-ID quotes. It does not sell items already in the inventory or another GE offer.

**Quick sell** uses the observed low price and passive mode uses the observed high price. These are public market observations, not the authenticated Copilot recommendation engine or guaranteed execution prices. The stream is independent of the Price Suggestor plugin and requires no Copilot login; no game account/bank data is sent to Copilot. If data is inaccessible or stale, new sales stop. An already-submitted transaction can still be reconciled/collected while the public data setting remains enabled.

## Recovery & limitations

- Manages one offer at a time; it does not cancel/reprice outstanding offers or interact with unrelated offers. A manually cancelled owned offer is collected and skipped for the remainder of the current session.
- A price warning, unexpected widget, changed inventory, or missing receipt stops the affected transaction instead of blindly confirming/repeating it.
- Pending work is written before the withdrawal, submission, and collection. One local seller instance can hold the recovery journal lock at a time.
- Resume on the original account/world. If the overlay reports manual review, disable the plugin and inspect the bank, inventory and exact GE slot. Restart only after reconciling the recorded action. If reconciliation cannot be proven, after **manually resolving all outstanding work** and stopping the plugin, back up and remove `%USERPROFILE%\.runelite\ksp-bank-seller\pending.properties` (or the equivalent path in the home directory) to start fresh. Never remove the record while the plugin is active.
- Session overlay reflects the actual quantity sold and GP reported by the owned GE offer after collection; it is not profit or historical accounting.
- Local client runtime validation is required for widget layout/interaction, price warnings and bank collection; automated regression tests do not connect to OSRS or the live Copilot service.

## Tests

Compile the root Java sources with Java 11 against Microbot 2.6.74 and the KSP Source Loader's generated PluginConstants shim. Compile the Java regression tests in `tests/` separately and run `net.runelite.client.plugins.microbot.kspbankseller.BankSellerTest` and `net.runelite.client.plugins.microbot.kspbankseller.CopilotPriceFeedTest` (the latter uses loopback HTTP).
