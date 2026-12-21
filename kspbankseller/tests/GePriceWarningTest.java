package net.runelite.client.plugins.microbot.kspbankseller;

import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

public final class GePriceWarningTest {
    private static int checks;
    private static void check(boolean ok, String name) {
        checks++;
        if (!ok) throw new AssertionError(name);
    }

    private static Widget widget(int id, String text, boolean hidden, Rectangle bounds, String[] actions, Widget... children) {
        return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[]{Widget.class}, (proxy,method,args) -> {
            switch (method.getName()) {
                case "getId": return id;
                case "getText": return text;
                case "isHidden": return hidden;
                case "getBounds": return bounds;
                case "getActions": return actions;
                case "getChildren": case "getDynamicChildren": return children;
                case "getStaticChildren": return new Widget[0];
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private static Widget node(int id, String text, Widget... children) {
        return widget(id,text,false,new Rectangle(0,0,100,100),null,children);
    }

    private static Widget button(int id, String label, int x) {
        return widget(id,"",false,new Rectangle(x,50,40,30),null,node(id,label));
    }

    public static void main(String[] args) {
        Widget popup = node(InterfaceID.GeOffers.POPUP,"");
        Widget universe = node(InterfaceID.Popupoverlay.UNIVERSE,"");
        Widget window = node(InterfaceID.Popupoverlay.WINDOW,"");
        Widget list = node(InterfaceID.Popupoverlay.LIST,"",node(InterfaceID.Popupoverlay.LIST,
                "<col=ff981f>Your offer is much lower than the guide price.<br>Are you sure you wish to place this offer?</col>"));
        Widget no = button(InterfaceID.Popupoverlay.BUTTON_0,"No",10);
        Widget yes = button(InterfaceID.Popupoverlay.BUTTON_1,"Yes",100);
        GePriceWarning.Buttons resolved = GePriceWarning.resolve(popup,universe,window,list,no,yes);
        check(resolved != null && resolved.select(true) == yes && resolved.select(false) == no, "inspector tree: dynamic text and actual Yes/No labels");
        Widget reversedYes = button(InterfaceID.Popupoverlay.BUTTON_0,"Yes",10);
        Widget reversedNo = button(InterfaceID.Popupoverlay.BUTTON_1,"No",100);
        resolved = GePriceWarning.resolve(popup,universe,window,list,reversedYes,reversedNo);
        check(resolved != null && resolved.yes == reversedYes, "does not assume button order");
        check(GePriceWarning.resolve(popup,universe,window,list,no,button(InterfaceID.Popupoverlay.BUTTON_1,"No",100)) == null, "ambiguous labels");
        check(GePriceWarning.resolve(popup,universe,window,list,no,button(InterfaceID.Popupoverlay.BUTTON_1,"Yes",10)) == null, "overlapping button bounds");
        check(GePriceWarning.resolve(popup,universe,window,list,no,widget(InterfaceID.Popupoverlay.BUTTON_1,"Yes",true,new Rectangle(100,50,40,30),null)) == null, "hidden Yes");
        check(GePriceWarning.resolve(popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"Your offer is much higher than the guide price. Are you sure you wish to place this offer?"),no,yes) == null, "higher-price warning not accepted");
        check(GePriceWarning.resolve(popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"Are you sure?"),no,yes) == null, "generic popup not accepted");
        check(GePriceWarning.resolve(popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"",widget(InterfaceID.Popupoverlay.LIST,GePriceWarning.LOW_PRICE,true,new Rectangle(0,0,20,20),null)),no,yes) == null, "hidden text not accepted");
        check(GePriceWarning.resolve(node(999,""),universe,window,list,no,yes) == null, "wrong popup host");
        check(GePriceWarning.resolve(popup,universe,null,list,no,yes) == null, "missing window");
        check(GePriceWarning.present(popup,universe), "unknown modal detected independently of button readiness");
        Widget actionYes = widget(InterfaceID.Popupoverlay.BUTTON_1,"",false,new Rectangle(100,50,40,30),new String[]{"Yes"});
        check(GePriceWarning.resolve(popup,universe,window,list,no,actionYes).yes == actionYes, "exact action alternative");
        SaleJournal.Entry e = new SaleJournal.Entry("Example","Coif",301,1169,1170,5,0,5,12,SaleJournal.Phase.SUBMIT,0,0);
        BankSellerClient.View v = new BankSellerClient.View();
        v.account = "Example"; v.world = 301; v.capacity = 3; v.slot = 1; v.quantity = 5; v.price = 12;
        v.usable = v.nearGe = v.geOpen = v.setup = v.sell = v.gePopup = v.lowPriceWarning = v.inventoryReady = true;
        v.selectedId = e.id; v.inventory.put(e.rawId,5);
        SalePolicy.Offer empty = new SalePolicy.Offer(0,0,0,0,0,GrandExchangeOfferState.EMPTY);
        for (int i=0; i<3; i++) v.offers.add(empty);
        check(GePriceWarning.matches(v,e), "journaled exact pending sell");
        check(!GePriceWarning.matches(v,e.phase(SaleJournal.Phase.QUEUED)), "unsubmitted/manual draft not confirmed");
        v.selectedId = e.rawId; check(GePriceWarning.matches(v,e), "noted item selection matches");
        v.selectedId = 999; check(!GePriceWarning.matches(v,e), "wrong item");
        v.selectedId = e.id; v.price = 11; check(!GePriceWarning.matches(v,e), "price changed");
        v.price = e.price; v.quantity = 4; check(!GePriceWarning.matches(v,e), "quantity changed");
        v.quantity = e.quantity; v.slot = 2; check(!GePriceWarning.matches(v,e), "slot changed");
        v.slot = 1; v.sell = false; check(!GePriceWarning.matches(v,e), "buy offer");
        v.sell = true; v.inventory.put(e.rawId,4); check(!GePriceWarning.matches(v,e), "held count changed");
        v.inventory.put(e.rawId,5); v.account = "Other"; check(!GePriceWarning.matches(v,e), "account changed");
        v.account = e.account; v.world = 302; check(!GePriceWarning.matches(v,e), "world changed");
        v.world = e.world; v.occupied.add(e.id); check(!GePriceWarning.matches(v,e), "duplicate offer");
        v.occupied.clear(); v.prompt = true; check(!GePriceWarning.matches(v,e), "chat input visible");
        v.prompt = false; v.lowPriceWarning = false; check(!GePriceWarning.matches(v,e), "unknown popup");
        v.lowPriceWarning = true; v.offers.set(0,new SalePolicy.Offer(e.id,e.quantity,0,e.price,0,GrandExchangeOfferState.SELLING));
        check(!GePriceWarning.matches(v,e), "offer already submitted; no duplicate confirmation");
        v.offers.set(0,empty); v.gePopup = false; check(!GePriceWarning.matches(v,e), "dismissed warning no second click");
        check(GePriceWarning.acceptPrice(e,12,true), "fresh matching quote");
        check(!GePriceWarning.acceptPrice(e,11,true), "quote changed: decline");
        check(!GePriceWarning.acceptPrice(e,0,true), "quote missing or stale: decline");
        check(!GePriceWarning.acceptPrice(e,12,false), "protected/ineligible item: decline");
        System.out.println("GE price-warning checks passed: " + checks);
    }
}
