package net.runelite.client.plugins.microbot.kspbankseller;

import java.awt.Rectangle;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

/** Recognize only the standard low-guide-price sell confirmation, not other GE dialogs. */
final class GePriceWarning {
    static final String LOW_PRICE = "Your offer is much lower than the guide price. Are you sure you wish to place this offer?";

    static final class Buttons {
        final Widget yes, no;
        Buttons(Widget yes, Widget no) { this.yes = yes; this.no = no; }
        Widget select(boolean accept) { return accept ? yes : no; }
    }

    private GePriceWarning() { }

    static boolean visible(Widget widget) { return widget != null && !widget.isHidden(); }

    static boolean present(Widget popup, Widget universe) {
        return visible(popup) && popup.getId() == InterfaceID.GeOffers.POPUP
                && visible(universe) && universe.getId() == InterfaceID.Popupoverlay.UNIVERSE;
    }

    static Buttons resolve(Widget popup, Widget universe, Widget window, Widget list, Widget a, Widget b) {
        if (!present(popup, universe) || !visible(window) || window.getId() != InterfaceID.Popupoverlay.WINDOW
                || !visible(list) || list.getId() != InterfaceID.Popupoverlay.LIST
                || !hasLabel(list, LOW_PRICE, false, 4)
                || !clickable(a, InterfaceID.Popupoverlay.BUTTON_0) || !clickable(b, InterfaceID.Popupoverlay.BUTTON_1)
                || a.getBounds().intersects(b.getBounds()))
            return null;
        // Match the visible text or exact action, including dynamic button text children.
        // Never assume that the left/right position or BUTTON_0 means Yes.
        boolean aYes = hasLabel(a,"Yes",true,4), bYes = hasLabel(b,"Yes",true,4);
        boolean aNo = hasLabel(a,"No",true,4), bNo = hasLabel(b,"No",true,4);
        if (aYes && !aNo && bNo && !bYes) return new Buttons(a,b);
        if (bYes && !bNo && aNo && !aYes) return new Buttons(b,a);
        return null;
    }

    private static boolean clickable(Widget w, int id) {
        if (!visible(w) || w.getId() != id) return false;
        Rectangle bounds = w.getBounds();
        return bounds != null && !bounds.isEmpty();
    }

    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("(?i)<br\\s*/?>", " ")
                .replaceAll("<[^>]*>", "").replace('\u00a0',' ')
                .replaceAll("\\s+", " ").trim();
    }

    private static boolean hasLabel(Widget w, String target, boolean actions, int depth) {
        if (!visible(w)) return false;
        if (target.equalsIgnoreCase(normalize(w.getText()))) return true;
        if (actions) {
            String[] options = w.getActions();
            if (options != null) for (String action : options)
                if (target.equalsIgnoreCase(normalize(action))) return true;
        }
        if (depth <= 0) return false;
        // The inspector shows the warning text at dynamic child 0 of LIST.
        for (Widget[] children : new Widget[][]{w.getChildren(), w.getDynamicChildren(), w.getStaticChildren()}) {
            if (children != null) for (Widget child : children)
                if (hasLabel(child,target,actions,depth-1)) return true;
        }
        return false;
    }

    static boolean acceptPrice(SaleJournal.Entry e, long currentQuote, boolean eligible) {
        return eligible && currentQuote > 0 && currentQuote == e.price;
    }

    /** SUBMIT is durable before the original Confirm click and remains pending until the sale receipt. */
    static boolean matches(BankSellerClient.View v, SaleJournal.Entry e) {
        return v != null && e != null && e.phase == SaleJournal.Phase.SUBMIT
                && v.usable && v.nearGe && !v.pin && v.geOpen && v.gePopup && v.lowPriceWarning
                && !v.prompt && v.inventoryReady && e.slot >= 0 && e.slot < v.capacity
                && v.offers.size() >= v.capacity && v.draft(e)
                && v.quantity == e.quantity && v.price == e.price
                && !v.occupied.contains(e.id) && !v.occupied.contains(e.rawId);
    }
}
