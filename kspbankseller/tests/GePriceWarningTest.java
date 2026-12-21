package net.runelite.client.plugins.microbot.kspbankseller;

import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.util.List;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.WidgetNode;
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

    private static WidgetNode attachment(long host, int group) {
        return (WidgetNode) Proxy.newProxyInstance(WidgetNode.class.getClassLoader(), new Class<?>[]{WidgetNode.class}, (proxy,method,args) -> {
            switch (method.getName()) {
                case "getHash": return host;
                case "getId": return group;
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    public static void main(String[] args) {
        WidgetNode attached = attachment(InterfaceID.GeOffers.POPUP,InterfaceID.Popupoverlay.UNIVERSE >>> 16);
        Widget popup = node(InterfaceID.GeOffers.POPUP,"");
        Widget universe = node(InterfaceID.Popupoverlay.UNIVERSE,"");
        Widget list = node(InterfaceID.Popupoverlay.LIST,"",node(InterfaceID.Popupoverlay.LIST,
                "<col=ff981f>Your offer is much lower than the guide price.<br>Are you sure you wish to place this offer?</col>"));
        Widget no = button(InterfaceID.Popupoverlay.BUTTON_0,"No",10);
        Widget yes = button(InterfaceID.Popupoverlay.BUTTON_1,"Yes",100);
        Widget window = node(InterfaceID.Popupoverlay.WINDOW,"",list,no,yes);
        GePriceWarning.Buttons resolved = GePriceWarning.resolve(attached,popup,universe,window,list,no,yes);
        check(resolved != null && resolved.select(true) == yes && resolved.select(false) == no, "inspector tree: dynamic text and actual Yes/No labels");
        Widget reversedYes = button(InterfaceID.Popupoverlay.BUTTON_0,"Yes",10);
        Widget reversedNo = button(InterfaceID.Popupoverlay.BUTTON_1,"No",100);
        resolved = GePriceWarning.resolve(attached,popup,universe,window,list,reversedYes,reversedNo);
        check(resolved != null && resolved.yes == reversedYes, "does not assume button order");
        check(GePriceWarning.resolve(attached,popup,universe,window,list,no,button(InterfaceID.Popupoverlay.BUTTON_1,"No",100)) == null, "ambiguous labels");
        check(GePriceWarning.resolve(attached,popup,universe,window,list,no,button(InterfaceID.Popupoverlay.BUTTON_1,"Yes",10)) == null, "overlapping button bounds");
        check(GePriceWarning.resolve(attached,popup,universe,window,list,no,widget(InterfaceID.Popupoverlay.BUTTON_1,"Yes",true,new Rectangle(100,50,40,30),null)) == null, "hidden Yes");
        check(GePriceWarning.resolve(attached,popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"Your offer is much higher than the guide price. Are you sure you wish to place this offer?"),no,yes) == null, "higher-price warning not accepted");
        check(GePriceWarning.resolve(attached,popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"Are you sure?"),no,yes) == null, "generic popup not accepted");
        check(GePriceWarning.resolve(attached,popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"",widget(InterfaceID.Popupoverlay.LIST,GePriceWarning.LOW_PRICE,true,new Rectangle(0,0,20,20),null)),no,yes) == null, "hidden text not accepted");
        check(GePriceWarning.resolve(attached,node(999,""),universe,window,list,no,yes) == null, "wrong popup host");
        check(GePriceWarning.resolve(attached,popup,universe,null,list,no,yes) == null, "missing window");
        check(GePriceWarning.present(attached,popup,universe,window), "unknown modal detected independently of button readiness");
        // Regression: a dismissed GE popup can remain in getWidget's cache with visible flags.
        check(!GePriceWarning.present(null,popup,universe,window), "detached cached popup cannot block overview");
        check(GePriceWarning.resolve(null,popup,universe,window,list,no,yes) == null, "detached cached buttons cannot be clicked");
        check(!GePriceWarning.present(attachment(999,289),popup,universe,window), "popup attached to unrelated host rejected");
        check(!GePriceWarning.present(attachment(InterfaceID.GeOffers.POPUP,465),popup,universe,window), "wrong attached group rejected");
        check(!GePriceWarning.present(attached,popup,universe,widget(InterfaceID.Popupoverlay.WINDOW,"",true,new Rectangle(0,0,100,100),null)), "hidden window rejected despite live attachment");
        check(!GePriceWarning.present(attached,popup,universe,widget(InterfaceID.Popupoverlay.WINDOW,"",false,new Rectangle(),null)), "zero-size window not a modal");
        check(!GePriceWarning.present(attached,popup,universe,null), "attachment without live window not a modal");
        check(!GePriceWarning.present(attached,popup,universe,node(InterfaceID.Popupoverlay.WINDOW,"")), "empty attached shell cannot block normal GE");
        check(!GePriceWarning.present(attached,popup,universe,node(InterfaceID.Popupoverlay.WINDOW,"",widget(InterfaceID.Popupoverlay.LIST,GePriceWarning.LOW_PRICE,true,new Rectangle(1,1,100,20),null))), "hidden cached content cannot block overview");
        check(GePriceWarning.present(attached,popup,universe,window) && GePriceWarning.resolve(attached,popup,universe,window,node(InterfaceID.Popupoverlay.LIST,"Unrelated dialog"),no,yes) == null, "real unknown modal remains blocked, cannot confirm");
        Widget actionYes = widget(InterfaceID.Popupoverlay.BUTTON_1,"",false,new Rectangle(100,50,40,30),new String[]{"Yes"});
        check(GePriceWarning.resolve(attached,popup,universe,window,list,no,actionYes).yes == actionYes, "exact action alternative");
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
        // Reproduce the reported screenshot: overview, two unmanaged offers, empty journal,
        // and a cached warning group with visible flags. Collection and new slot selection resume.
        v.setup = false; v.sell = false; v.geOpen = true; v.detail = false;
        v.gePopup = GePriceWarning.present(null,popup,universe,window);
        v.offers.set(0,new SalePolicy.Offer(1446,1,1,1266,1266,GrandExchangeOfferState.SOLD));
        v.offers.set(1,new SalePolicy.Offer(1297,1,0,285,0,GrandExchangeOfferState.SELLING));
        check(v.overview(), "cached popup does not obstruct normal GE overview");
        check(SaleBatch.nextSlot(v,List.of(),8) == 2, "free slot available with two unmanaged offers");
        check(SaleCollection.canDispatch(v,SaleCollection.prepare(v,List.of(),true),true), "global collect can free completed unmanaged offer with empty journal");
        v.gePopup = GePriceWarning.present(attached,popup,universe,window);
        check(!v.overview() && !SaleCollection.canDispatch(v,List.of(),true), "actual warning still prevents an unrelated Collect action");
        System.out.println("GE price-warning checks passed: " + checks);
    }
}
