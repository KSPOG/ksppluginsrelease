package net.runelite.client.plugins.microbot.kspcopilotpriceassistant;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.VarClientStr;
import net.runelite.api.WorldType;
import net.runelite.api.widgets.ComponentID;
import net.runelite.api.widgets.Widget;

public final class GeOfferReaderTest {
    private static int cases;
    private static void check(boolean value, String message) {
        cases++;
        if (!value) throw new AssertionError(message);
    }

    private static final class WidgetStub {
        boolean hidden;
        String text = "";
        final Map<Integer, Widget> children = new HashMap<>();
        final Widget proxy = (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(),
                new Class<?>[]{Widget.class}, (p, method, args) -> {
                    switch (method.getName()) {
                        case "isHidden": return hidden;
                        case "getText": return text;
                        case "getChild": return children.get((Integer) args[0]);
                        case "setText": text = (String) args[0]; return p;
                        default: throw new AssertionError("Unexpected widget call: " + method.getName());
                    }
                });
    }

    private static final class ClientStub {
        int rawId = 101, side = 0, slot = 1, mode = 7, world = 301, writes;
        String input = "";
        boolean membersItem;
        GameState state = GameState.LOGGED_IN;
        EnumSet<WorldType> types = EnumSet.noneOf(WorldType.class);
        final Map<Integer, Widget> widgets = new HashMap<>();
        final WidgetStub window = new WidgetStub(), offer = new WidgetStub(),
                heading = new WidgetStub(), confirm = new WidgetStub(), title = new WidgetStub(),
                priceInput = new WidgetStub(), search = new WidgetStub();

        final Client proxy = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
                new Class<?>[]{Client.class}, (p, method, args) -> {
                    switch (method.getName()) {
                        case "getGameState": return state;
                        case "getWorldType": return types;
                        case "getWorld": return world;
                        case "getWidget": return widgets.get((Integer) args[0]);
                        case "getVarpValue": return (Integer) args[0] == 1151 ? rawId : 0;
                        case "getVarbitValue":
                            int id = (Integer) args[0];
                            return id == 4397 ? side : id == 4439 ? slot : 0;
                        case "getVarcIntValue": return mode;
                        case "setVarcStrValue":
                            check((Integer) args[0] == VarClientStr.INPUT_TEXT, "Only price input varc can be written");
                            input = (String) args[1]; writes++; return null;
                        default: throw new AssertionError("Unexpected client call: " + method.getName());
                    }
                });

        ClientStub() {
            widgets.put(ComponentID.GRAND_EXCHANGE_WINDOW_CONTAINER, window.proxy);
            widgets.put(ComponentID.GRAND_EXCHANGE_OFFER_CONTAINER, offer.proxy);
            widgets.put(ComponentID.CHATBOX_TITLE, title.proxy);
            widgets.put(ComponentID.CHATBOX_FULL_INPUT, priceInput.proxy);
            widgets.put(10616885, search.proxy);
            search.hidden = true;
            heading.text = "Buy offer";
            title.text = "Set a price for each item:";
            offer.children.put(20, heading.proxy);
            offer.children.put(58, confirm.proxy);
        }

        ItemComposition item(int id) {
            check(id == 100, "Lookup only canonical item ID");
            return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),
                    new Class<?>[]{ItemComposition.class}, (p, method, args) -> {
                        switch (method.getName()) {
                            case "getName": return "Test item";
                            case "isMembers": return membersItem;
                            default: throw new AssertionError("Unexpected item call: " + method.getName());
                        }
                    });
        }
    }

    public static void main(String[] args) {
        ClientStub c = new ClientStub();
        GeOfferReader reader = new GeOfferReader(c.proxy, id -> 100, c::item);
        OfferContext buy = reader.read();
        check(buy != null && buy.rawId == 101 && buy.itemId == 100 && !buy.sell && buy.pricePrompt, "Detect buy using widget, ID, and name");
        check(reader.fill(buy, 123), "Fill buy price");
        check(c.writes == 1 && c.input.equals("123") && c.priceInput.text.equals("123*"), "Only chatbox value changed");
        c.title.text = "How many do you wish to buy?";
        check(!reader.fill(buy, 456) && c.writes == 1, "Do not touch quantity prompt");
        c.title.text = "Set a price for each item:";
        c.side = 1;
        check(reader.read() == null, "Reject side/heading disagreement");
        c.heading.text = "Sell offer";
        check(!reader.fill(buy, 456) && c.writes == 1, "Reject changed offer side");
        OfferContext sell = reader.read();
        check(sell != null && sell.sell, "Detect sell");
        c.rawId = 102;
        check(!reader.fill(sell, 456) && c.writes == 1, "Reject changed raw item");
        c.rawId = 101;
        c.search.hidden = false;
        check(reader.read() == null && !reader.fill(sell, 456), "Ignore GE search");
        c.search.hidden = true;
        c.confirm.hidden = true;
        check(reader.read() == null && !reader.fill(sell, 456), "Ignore non-setup GE screen");
        c.confirm.hidden = false;
        c.priceInput.hidden = true;
        check(!reader.fill(sell, 456), "Reject invisible input");
        c.priceInput.hidden = false;
        c.mode = 0;
        check(!reader.fill(sell, 456), "Reject unrelated chatbox mode");
        c.mode = 7;
        c.membersItem = true;
        check(!reader.read().eligible(), "Disallow P2P item in F2P");
        c.types = EnumSet.of(WorldType.MEMBERS);
        c.world = 302;
        OfferContext members = reader.read();
        check(members != null && members.eligible() && members.membersWorld, "P2P supported");
        check(!reader.fill(members, 5_000_000_000L), "Refuse overflow in int prompt");
        c.mode = 30;
        check(reader.fill(members, 5_000_000_000L) && c.input.equals("5000000000"), "Long price in long prompt");
        c.types.add(WorldType.DEADMAN);
        check(reader.read() == null && !reader.fill(members, 456), "Reject other economy");
        c.types.remove(WorldType.DEADMAN);
        c.window.hidden = true;
        check(reader.read() == null && !reader.fill(members, 456), "Closed exchange");
        c.window.hidden = false;
        c.state = GameState.LOGIN_SCREEN;
        check(reader.read() == null && !reader.fill(members, 456), "Logged out");
        check(c.writes == 2, "No unauthorized input writes");
        System.out.println("GE widget regressions passed: " + cases);
    }
}
