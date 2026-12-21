# KSP Bank Seller v0.0.2

Automatic liquidation of eligible Grand Exchange items from the bank using the same public Flipping Copilot market feed as KSP Price Suggestor. Supports regular members and free-to-play worlds (including skill-total worlds). Special/PvP worlds, unsafe locations and unverified client state are refused.

## Start

1. Start at the Grand Exchange, unlock the bank if necessary, and leave at least one free inventory space.
2. Enable KSP Bank Seller in Microbot 2.6.74 or compatible later clients.
3. Review **Protected items**, **Keep per item**, minimum price, maximum whole-stack size and concurrent offers. Empty protections and zero reserve mean **all eligible bank assets may be sold**. A nonzero keep-per-item reserve prevents Withdraw-All; above-limit stacks are skipped (never split).
4. Enable **Copilot public data** only when permitted to access the service. Enable **Automatically sell bank items** to begin.
5. Disable automatic selling or the plugin to stop new actions. Do not manually edit inventory or GE offers while the plugin controls them.

The plugin selects eligible stock by highest whole-stack value, reserves available GE slots, enables and verifies Withdraw-as-Note (bank varbit 3958), and uses **Withdraw-All** for each eligible distinct stack before closing the bank. It checks the complete bank-to-inventory delta for each withdrawal, verifies each sell widget/item ID/slot/quantity/price, and submits all queued stacks without waiting for earlier offers to finish. Default concurrency is all available slots (up to 3 on F2P and 8 on members worlds); the configurable limit can reduce this. It collects completed owned offers to the bank and refills free slots while other owned sales remain live. Items with a verified reciprocal noted form always use that form. Native stackables with no noted ID remain stackable; unnotable non-stackables or broken note links are skipped. The maximum entire-stack setting defaults to the integer limit; a lower saved setting is retained. The whole stack must also fit the maximum offer GP value. No Withdraw-X fallback is used. It does not withdraw or sell coins, platinum tokens, placeholders, items without both positive tradeability flags (including `ItemComposition.isGeTradeable()`), members items on F2P, protected items, or items without fresh exact-ID quotes. It does not sell items already in the inventory or another GE offer.

**Quick sell** uses the observed low price and passive mode uses the observed high price. These are public market observations, not the authenticated Copilot recommendation engine or guaranteed execution prices. The stream is independent of the Price Suggestor plugin and requires no Copilot login; no game account/bank data is sent to Copilot. If data is inaccessible or stale, new sales stop. An already-submitted transaction can still be reconciled/collected while the public data setting remains enabled.

## Recovery & limitations

- Manages multiple concurrent owned offers, one irreversible action at a time. Never cancels/reprices outstanding offers or collects unrelated offers. A manually cancelled owned offer is collected and skipped for the remainder of the current session. A foreign slot or unexpected inventory change pauses the batch.
- A price warning, unexpected widget, changed inventory, or missing receipt stops the affected transaction instead of blindly confirming/repeating it.
- Every pending stack and owned offer is written into a single atomic multi-entry recovery journal before withdrawal, submission and collection. The v0.0.1 single-entry record is supported on upgrade. One local seller instance can hold the recovery journal lock at a time.
- Resume on the original account/world. If the overlay reports manual review, disable the plugin and inspect the bank, inventory and exact GE slot. Restart only after reconciling the recorded action. If reconciliation cannot be proven, after **manually resolving all outstanding work** and stopping the plugin, back up and remove `%USERPROFILE%\.runelite\ksp-bank-seller\pending.properties` (or the equivalent path in the home directory) to start fresh. Never remove the record while the plugin is active.
- Session overlay reflects the actual quantity sold and GP reported by the owned GE offer after collection; it is not profit or historical accounting.
- Local client runtime validation is required for widget layout/interaction, price warnings and bank collection; automated regression tests do not connect to OSRS or the live Copilot service.

## Tests

Compile the root Java sources with Java 11 against Microbot 2.6.74 and the KSP Source Loader's generated PluginConstants shim. Compile the Java regression tests in `tests/` separately and run `net.runelite.client.plugins.microbot.kspbankseller.BankSellerTest` and `net.runelite.client.plugins.microbot.kspbankseller.CopilotPriceFeedTest` (the latter uses loopback HTTP).
