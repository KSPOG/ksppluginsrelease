package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import java.util.EnumSet;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.VarClientInt;
import net.runelite.api.VarClientStr;
import net.runelite.api.WorldType;
import net.runelite.api.widgets.ComponentID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.ItemManager;

/** Client-thread-only adapter. Numeric GE identifiers verified against the supplied Copilot JAR and Microbot 2.6.74. */
final class GeOfferReader {
    private static final int OFFER_ITEM_VARP = 1151;
    private static final int OFFER_SIDE_VARBIT = 4397;
    private static final int OPEN_SLOT_VARBIT = 4439;
    private static final int OFFER_TITLE_CHILD = 20;
    private static final int CONFIRM_CHILD = 58;
    private static final int GE_SEARCH = 10616885;
    private static final String PRICE_PROMPT = "Set a price for each item:";

    private final Client client;
    private final IntUnaryOperator canonicalize;
    private final IntFunction<ItemComposition> itemLookup;

    GeOfferReader(Client client, ItemManager items) {
        this(client, items::canonicalize, items::getItemComposition);
    }

    GeOfferReader(Client client, IntUnaryOperator canonicalize, IntFunction<ItemComposition> itemLookup) {
        this.client = client;
        this.canonicalize = canonicalize;
        this.itemLookup = itemLookup;
    }

    boolean supportedWorld() {
        if (client.getGameState() != GameState.LOGGED_IN) return false;
        EnumSet<WorldType> types = client.getWorldType();
        if (types == null) return false;
        return !types.contains(WorldType.HARDCORE_MAIN) && !types.contains(WorldType.DEADMAN)
                && !types.contains(WorldType.FRESH_START_WORLD) && !types.contains(WorldType.SEASONAL)
                && !types.contains(WorldType.BETA_WORLD) && !types.contains(WorldType.NOSAVE_MODE)
                && !types.contains(WorldType.TOURNAMENT_WORLD) && !types.contains(WorldType.QUEST_SPEEDRUNNING)
                && !types.contains(WorldType.PVP_ARENA) && !types.contains(WorldType.LAST_MAN_STANDING);
    }

    boolean geOpen() {
        return client.getGameState() == GameState.LOGGED_IN
                && visible(client.getWidget(ComponentID.GRAND_EXCHANGE_WINDOW_CONTAINER));
    }

    OfferContext read() {
        if (!geOpen() || !supportedWorld() || visible(client.getWidget(GE_SEARCH))) return null;
        Widget container = client.getWidget(ComponentID.GRAND_EXCHANGE_OFFER_CONTAINER);
        if (!visible(container) || !visible(container.getChild(CONFIRM_CHILD))) return null;

        int rawId = client.getVarpValue(OFFER_ITEM_VARP);
        int side = client.getVarbitValue(OFFER_SIDE_VARBIT);
        int slot = client.getVarbitValue(OPEN_SLOT_VARBIT);
        if (rawId <= 0 || (side != 0 && side != 1) || slot < 1 || slot > 8) return null;
        Widget title = container.getChild(OFFER_TITLE_CHILD);
        if (!visible(title) || !(side == 1 ? "Sell offer" : "Buy offer").equals(title.getText())) return null;

        int canonical = canonicalize.applyAsInt(rawId);
        if (canonical <= 0) return null;
        ItemComposition item = itemLookup.apply(canonical);
        if (item == null || item.getName() == null || item.getName().trim().isEmpty()
                || "null".equalsIgnoreCase(item.getName())) return null;
        boolean members = client.getWorldType().contains(WorldType.MEMBERS);
        return new OfferContext(client.getWorld(), slot, rawId, canonical, side == 1, members,
                item.isMembers(), pricePrompt(), item.getName());
    }

    private boolean pricePrompt() {
        Widget input = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
        Widget title = client.getWidget(ComponentID.CHATBOX_TITLE);
        int mode = client.getVarcIntValue(VarClientInt.INPUT_TYPE);
        return (mode == 7 || mode == 30) && visible(input) && visible(title)
                && PRICE_PROMPT.equals(title.getText());
    }

    /** Fill the typed value and visible chatbox, never dispatch enter/offer confirmation. */
    boolean fill(OfferContext expected, long price) {
        if (price <= 0 || expected == null || !expected.canFill(read())) return false;
        Widget input = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
        if (!visible(input) || !pricePrompt() || !supportsPrice(client.getVarcIntValue(VarClientInt.INPUT_TYPE), price)) return false;
        String value = Long.toString(price);
        client.setVarcStrValue(VarClientStr.INPUT_TEXT, value);
        input.setText(value + "*");
        return true;
    }

    boolean supportsCurrentPrice(long price) {
        return supportsPrice(client.getVarcIntValue(VarClientInt.INPUT_TYPE), price);
    }

    static boolean supportsPrice(int inputType, long price) {
        return price > 0 && (inputType == 30 || (inputType == 7 && price <= Integer.MAX_VALUE));
    }

    private static boolean visible(Widget widget) { return widget != null && !widget.isHidden(); }
}
