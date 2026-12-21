package net.runelite.client.plugins.microbot.kspbankseller;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.HashTable;
import net.runelite.api.WidgetNode;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.Point;
import net.runelite.api.VarClientInt;
import net.runelite.api.VarClientStr;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.ComponentID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.player.Rs2Pvp;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/** All raw client reads occur on the client thread; the engine owns the worker and its actions. */
final class BankSellerClient {
    static final int QUANTITY = 4396, SIDE = 4397, SLOT = 4439, ITEM = 1151, PRICE = 5753;
    static final int QUANTITY_CHILD = 51, PRICE_CHILD = 54, CONFIRM_CHILD = 58;
    static final String QUANTITY_PROMPT = "How many do you wish to sell?", PRICE_PROMPT = "Set a price for each item:";
    private final Client client;
    private final ClientThread thread;

    BankSellerClient(Client client, ClientThread thread) { this.client = client; this.thread = thread; }

    static final class View {
        String account;
        int world, free, bankEpoch, slot, selectedId, quantity, capacity;
        long price;
        boolean members, usable, nearGe, bankOpen, geOpen, setup, detail, noteMode, pin, prompt, sell, inventoryReady;
        String promptText;
        boolean gePopup, lowPriceWarning;
        final Map<Integer,Integer> bank = new HashMap<>(), inventory = new HashMap<>();
        final List<SalePolicy.Stock> stock = new ArrayList<>();
        final Set<Integer> occupied = new HashSet<>();
        final List<SalePolicy.Offer> offers = new ArrayList<>();
        int count(int id) { return inventory.getOrDefault(id, 0); }
        int bankCount(int id) { return bank.getOrDefault(id, 0); }
        boolean same(SaleJournal.Entry e) { return account != null && account.equals(e.account) && world == e.world; }
        boolean sameAccount(String name, int worldId) { return account != null && account.equals(name) && world == worldId; }
        boolean overview() { return geOpen && !setup && !detail && !prompt && !gePopup; }
        SalePolicy.Offer offer(int slot) { return slot >= 0 && slot < offers.size() ? offers.get(slot) : null; }
        int firstFree() {
            if (offers.size() < capacity) return -1;
            for (int i = 0; i < capacity; i++) if (offer(i) != null && offer(i).empty()) return i;
            return -1;
        }
        boolean held(SaleJournal.Entry e) {
            return inventoryReady && count(e.rawId) == e.quantity && (e.rawId == e.id || count(e.id) == 0);
        }
        boolean absent(SaleJournal.Entry e) { return inventoryReady && count(e.rawId) == 0 && count(e.id) == 0; }
        boolean draft(SaleJournal.Entry e) {
            return same(e) && setup && sell && slot == e.slot + 1
                    && (selectedId == e.id || selectedId == e.rawId) && held(e)
                    && offer(e.slot) != null && offer(e.slot).empty();
        }
    }

    View read(boolean scanBank) {
        return thread.runOnClientThreadOptional(() -> snapshot(scanBank), 2500).orElse(null);
    }

    private View snapshot(boolean scanBank) {
        View v = new View();
        if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null) return v;
        v.account = client.getLocalPlayer().getName();
        v.world = client.getWorld();
        EnumSet<WorldType> types = client.getWorldType();
        if (types == null || v.account == null) return v;
        v.members = types.contains(WorldType.MEMBERS);
        v.capacity = v.members ? 8 : 3;
        EnumSet<WorldType> allowed = EnumSet.of(WorldType.MEMBERS, WorldType.SKILL_TOTAL);
        v.usable = allowed.containsAll(types) && !Rs2Pvp.isInWilderness() && !Rs2Player.IsInInstance()
                && !Rs2Player.isInCombat() && !Microbot.pauseAllScripts.get();
        v.nearGe = client.getLocalPlayer().getWorldLocation().distanceTo(BankLocation.GRAND_EXCHANGE.getWorldPoint()) <= 14;
        v.bankOpen = Rs2Bank.isOpen();
        v.bankEpoch = Rs2Bank.getBankLiveEpoch();
        v.noteMode = client.getVarbitValue(VarbitID.BANK_WITHDRAWNOTES) == 1;
        v.pin = Rs2Bank.isBankPinWidgetVisible();
        v.geOpen = Rs2GrandExchange.isOpen();
        Widget container = client.getWidget(ComponentID.GRAND_EXCHANGE_OFFER_CONTAINER);
        v.setup = v.geOpen && visible(container);
        v.detail = v.geOpen && Rs2GrandExchange.isOfferScreenOpen();
        v.slot = client.getVarbitValue(SLOT);
        v.selectedId = client.getVarpValue(ITEM);
        v.quantity = client.getVarbitValue(QUANTITY);
        v.price = client.getVarpLongValue(PRICE);
        Widget title = v.setup ? container.getChild(20) : null;
        v.sell = v.setup && visible(title) && "Sell offer".equals(title.getText())
                && client.getVarbitValue(SIDE) == 1 && visible(container.getChild(CONFIRM_CHILD));
        v.gePopup = v.geOpen && GePriceWarning.present(popupAttachment(), client.getWidget(InterfaceID.GeOffers.POPUP),
                client.getWidget(InterfaceID.Popupoverlay.UNIVERSE), client.getWidget(InterfaceID.Popupoverlay.WINDOW));
        v.lowPriceWarning = v.gePopup && warningButtons() != null;
        Widget input = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
        Widget promptTitle = client.getWidget(ComponentID.CHATBOX_TITLE);
        int mode = client.getVarcIntValue(VarClientInt.INPUT_TYPE);
        // Any visible chatbox prompt prevents navigating or confirming; only exact prompts can be filled.
        v.prompt = visible(input);
        v.promptText = v.prompt && visible(promptTitle) && (mode == 7 || mode == 30) ? promptTitle.getText() : null;
        ItemContainer inv = client.getItemContainer(InventoryID.INV);
        if (inv != null && inv.getItems() != null) {
            v.inventoryReady = true; v.free = 28;
            for (Item item : inv.getItems()) if (item != null && item.getId() > 0 && item.getQuantity() > 0) {
                v.free--; v.inventory.merge(item.getId(), item.getQuantity(), BankSellerClient::safeAdd);
            }
            v.free = Math.max(0, v.free);
        }
        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        if (offers != null) for (GrandExchangeOffer o : offers) {
            SalePolicy.Offer offer = o == null || o.getState() == null ? null :
                    new SalePolicy.Offer(o.getItemId(), o.getTotalQuantity(), o.getQuantitySold(), o.getPrice(), o.getSpent(), o.getState());
            v.offers.add(offer);
            if (offer != null && !offer.empty()) v.occupied.add(offer.id);
        }
        ItemContainer bank = v.bankOpen ? client.getItemContainer(InventoryID.BANK) : null;
        if (bank != null && bank.getItems() != null) {
            for (Item item : bank.getItems()) if (item != null && item.getId() > 0 && item.getQuantity() > 0)
                v.bank.merge(item.getId(), item.getQuantity(), BankSellerClient::safeAdd);
            if (scanBank) for (Map.Entry<Integer,Integer> row : v.bank.entrySet()) {
                SalePolicy.Stock stock = stock(row.getKey(), row.getValue());
                if (stock != null) v.stock.add(stock);
            }
        }
        return v;
    }

    private SalePolicy.Stock stock(int id, int quantity) {
        return resolveStock(id, quantity, client::getItemDefinition);
    }

    /** Prefer a verified reciprocal noted item even if the original is already stackable. */
    static SalePolicy.Stock resolveStock(int id, int quantity, IntFunction<ItemComposition> definitions) {
        ItemComposition def = definitions.apply(id);
        if (def == null) return null;
        boolean normal = def.getNote() == -1 && def.getPlaceholderTemplateId() == -1;
        int raw = id;
        boolean noted = false;
        int linked = def.getLinkedNoteId();
        if (normal && linked > 0) {
            ItemComposition note = definitions.apply(linked);
            if (linked == id || note == null || note.getNote() == -1 || note.getLinkedNoteId() != id
                    || note.getPlaceholderTemplateId() != -1 || !note.isStackable()) return null;
            raw = linked; noted = true;
        }
        // Unnotable non-stackables must stay in the bank. Naturally stackable items with
        // no noted ID can still be withdrawn in note mode as their original stack.
        return new SalePolicy.Stock(id, raw, quantity, def.getName(), def.isTradeable(), def.isGeTradeable(),
                normal, def.isMembers(), def.isStackable(), noted);
    }

    Widget withdrawNoteButton() {
        return thread.runOnClientThreadOptional(() -> {
            if (!Rs2Bank.isOpen() || client.getVarbitValue(VarbitID.BANK_WITHDRAWNOTES) == 1) return null;
            // Pinned client defines NOTE_GRAPHIC=786458 and NOTE=786457.
            for (int id : new int[]{InterfaceID.Bankmain.NOTE_GRAPHIC, InterfaceID.Bankmain.NOTE}) {
                Widget w = client.getWidget(id);
                if (visible(w) && w.getBounds() != null && !w.getBounds().isEmpty()) return w;
            }
            return null;
        }, 2500).orElse(null);
    }

    enum CollectDispatch { SENT, REFUSED, UNCERTAIN }

    /** Same overview widget and CC_OP action as the pinned SDK Collect-to-bank helper.
     * Invoke directly after the client-thread ownership check; never deposit the player's inventory. */
    CollectDispatch collectToBank(Collection<SaleJournal.Entry> intents, boolean allowExternal, BooleanSupplier authorized) {
        return thread.runOnClientThreadOptional(() -> {
            View v = snapshot(false);
            if (!authorized.getAsBoolean() || !v.usable || !v.nearGe || v.pin
                    || !SaleCollection.canDispatch(v, intents, allowExternal)) return CollectDispatch.REFUSED;
            Widget collect = client.getWidget(InterfaceID.GeOffers.COLLECTALL);
            if (!visible(collect) || collect.getBounds() == null || collect.getBounds().isEmpty())
                return CollectDispatch.REFUSED;
            // Pinned Microbot: Collect to bank is CC_OP identifier 2 on COLLECTALL (30474246).
            String[] actions = collect.getActions();
            if (actions != null && actions.length > 1 && actions[1] != null
                    && !"Collect to bank".equalsIgnoreCase(actions[1].trim())) return CollectDispatch.REFUSED;
            client.menuAction(0, collect.getId(), MenuAction.CC_OP, 2, -1, "Collect to bank", "");
            return CollectDispatch.SENT;
        }, 2500).orElse(CollectDispatch.UNCERTAIN);
    }

    private WidgetNode popupAttachment() {
        HashTable<WidgetNode> components = client.getComponentTable();
        return components == null ? null : components.get(InterfaceID.GeOffers.POPUP);
    }

    private GePriceWarning.Buttons warningButtons() {
        return GePriceWarning.resolve(popupAttachment(), client.getWidget(InterfaceID.GeOffers.POPUP),
                client.getWidget(InterfaceID.Popupoverlay.UNIVERSE), client.getWidget(InterfaceID.Popupoverlay.WINDOW),
                client.getWidget(InterfaceID.Popupoverlay.LIST), client.getWidget(InterfaceID.Popupoverlay.BUTTON_0),
                client.getWidget(InterfaceID.Popupoverlay.BUTTON_1));
    }

    private Rectangle warningBounds(SaleJournal.Entry e, boolean accept, BooleanSupplier permitted) {
        View v = snapshot(false);
        if (!permitted.getAsBoolean() || !GePriceWarning.matches(v,e)) return null;
        GePriceWarning.Buttons buttons = warningButtons();
        Widget choice = buttons == null ? null : buttons.select(accept);
        Rectangle bounds = choice == null ? null : choice.getBounds();
        return bounds == null || bounds.isEmpty() ? null : new Rectangle(bounds);
    }

    /** Use the pinned SDK's guarded mouse click. Revalidate on the client thread just before
     * mouse-down, including the selected button's current bounds; never click a generic Yes. */
    boolean respondToPriceWarning(SaleJournal.Entry e, boolean accept, BooleanSupplier permitted) {
        Rectangle bounds = thread.runOnClientThreadOptional(() -> warningBounds(e,accept,permitted),2500).orElse(null);
        if (bounds == null || !permitted.getAsBoolean()) return false;
        Point point = new Point(bounds.x + bounds.width/2, bounds.y + bounds.height/2);
        Microbot.getMouse().click(point, () -> permitted.getAsBoolean()
                && thread.runOnClientThreadOptional(() -> {
                    Rectangle current = warningBounds(e,accept,permitted);
                    return current != null && current.contains(point.getX(),point.getY());
                },2500).orElse(false));
        // The worker still requires an observed receipt; the guarded gesture can be refused.
        return true;
    }

    boolean stillEligible(SaleJournal.Entry e, Set<String> exclusions) {
        return thread.runOnClientThreadOptional(() -> {
            View v = snapshot(false);
            SalePolicy.Stock s = stock(e.id, e.quantity);
            return v.usable && v.nearGe && v.same(e) && SalePolicy.eligible(s, v.members, exclusions)
                    && s.rawId == e.rawId;
        }, 2500).orElse(false);
    }

    /** Return a verified live widget only while the intended offer and slot remain selected. */
    Widget button(SaleJournal.Entry e, int child) {
        return thread.runOnClientThreadOptional(() -> {
            View v = snapshot(false);
            if (!v.usable || !v.nearGe || !v.draft(e) || v.prompt || v.gePopup) return null;
            Widget container = client.getWidget(ComponentID.GRAND_EXCHANGE_OFFER_CONTAINER);
            Widget w = container == null ? null : container.getChild(child);
            return visible(w) ? w : null;
        }, 2500).orElse(null);
    }

    boolean fill(SaleJournal.Entry e, String prompt, long value, BooleanSupplier authorized) {
        return thread.runOnClientThreadOptional(() -> {
            View v = snapshot(false);
            if (!authorized.getAsBoolean() || !v.usable || !v.nearGe || !v.draft(e)
                    || v.gePopup || !prompt.equals(v.promptText) || value <= 0 || value > Integer.MAX_VALUE) return false;
            Widget input = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
            if (!visible(input)) return false;
            String text = Long.toString(value);
            client.setVarcStrValue(VarClientStr.INPUT_TEXT, text);
            input.setText(text + "*");
            return true;
        }, 2500).orElse(false);
    }

    private static boolean visible(Widget w) { return w != null && !w.isHidden(); }
    private static int safeAdd(int a, int b) { return (int) Math.min(Integer.MAX_VALUE, (long) a + b); }
}
