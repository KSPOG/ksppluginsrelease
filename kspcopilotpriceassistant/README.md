# KSP Price Suggestor v0.0.2

Independent, manual Grand Exchange price assistant for Microbot 2.6.74 / Java 11.
It is intentionally separate from KSP Standalone GE Flipper and does not execute offers automatically.

## Setup and use

1. Enable the plugin in Microbot / KSP Source Loader.
2. In plugin settings, enable **Enable Copilot public data** only if you have permission to use this third-party endpoint.
3. Open the Grand Exchange, then select an item in a Buy or Sell offer.
4. The overlay displays the automatically detected item name and canonical GE item ID,
   offer direction, whether the world and item are F2P or P2P, suggested buy and sell,
   price freshness, connection status, and active mode.
5. Click the GE's **Enter price** control.
6. Press **Ctrl+Shift+P** (or your configured shortcut) to fill the existing price
   prompt. Review the value and press Enter yourself, then manually confirm the offer.

The assistant never changes quantity, presses Enter, confirms, places, cancels, or collects offers.
It will not fill a quantity dialogue, search dialogue, another item's offer,
a closed GE, an unsupported alternate economy, a stale/unavailable quote, or
an item that is members-only on a free world. An out-of-range value is refused
in a 32-bit numeric prompt; 64-bit quotes are retained for the client's long prompt.

## Pricing

- **Flip / passive** (default): observed low price for a buy and observed high price for a sell.
- **Quick trade / aggressive**: observed high price for a buy and observed low price for a sell.
- Both F2P and P2P items use the provider's normal OSRS public market feed.
  This is shared normal-market data, not separate F2P/P2P price streams.
- Zero, missing, crossed, future-dated, disconnected, or stale quotes are not used.
  The user-configured maximum age (default 30 minutes) applies to both price sides.
- The displayed prices are estimates derived from recent observed trades, not guaranteed executions
  and not the authenticated Copilot plugin's personalized buy_price/sell_price recommendations.
  No API token, credentials, account/player identity, or offer history are collected or sent.
- No silent fallback to another pricing source.

## Data access

The public protobuf stream adapter and loopback tests are isolated adaptations of
`kspstandaloneflipper/CopilotPriceFeed.java` and `CopilotMarketProtocol.java`
already present in this repository. Independent packaging avoids requiring another plugin
to be enabled. It starts only while the normal GE is open and the user enables public data;
the connection is closed when the GE closes or the plugin shuts down. HTTP denial and
server backoff are respected even across GE open/close. This is not a private API integration.
Review [the provider's terms](https://flippingcopilot.com/legal-and-tos#tos) and obtain
permission where required. Live endpoint availability/usage permission has not been verified.

## Validation

- Compile against the actual Microbot 2.6.74 JAR.
- Java 11 classfile output; no direct dependency on the Copilot JAR.
- Regression tests: quote interpretation, freshness, bounds, world/item eligibility,
  exact GE offer/widget identity, numeric price prompt, revalidation,
  protocol framing, updates, loopback transport and rate-limit/denial handling.
- In-client validation is still required: fresh prices for an F2P and P2P item,
  a buy and a sell, changed item/slot, quantity prompt, hotkey, plugin reload.

With a full JDK 11+ (substitute your Microbot JAR path), from the repository root:

```bash
mkdir -p build/copilot-price
python3 tools/check_plugin_descriptors.py --constants-dir build/copilot-constants
javac --release 11 -proc:none -cp /path/to/microbot-2.6.74.jar -d build/copilot-price \
  build/copilot-constants/net/runelite/client/plugins/microbot/PluginConstants.java \
  kspcopilotpriceassistant/*.java kspcopilotpriceassistant/tests/*.java
for test in PriceAssistantTest GeOfferReaderTest CopilotPriceFeedTest; do
  java -ea -cp build/copilot-price:/path/to/microbot-2.6.74.jar \
    net.runelite.client.plugins.microbot.kspcopilotpriceassistant.$test
done
```
