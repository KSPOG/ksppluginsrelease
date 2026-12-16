package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

public final class KspChristmasLetterTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static Widget widget(int id, String text, String[] actions, Rectangle bounds, Widget... children) {
        return widgetWithSprite(id, text, actions, bounds, -1, false, children);
    }

    private static Widget widgetWithSprite(int id, String text, String[] actions, Rectangle bounds,
                                           int spriteId, boolean hidden, Widget... children) {
        return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[]{Widget.class},
                (instance, method, args) -> {
                    switch (method.getName()) {
                        case "getId": return id;
                        case "getText": return text;
                        case "getActions": return actions;
                        case "getBounds": return bounds;
                        case "getStaticChildren": return children;
                        case "isHidden": return hidden;
                        case "getSpriteId": return spriteId;
                        default: return null;
                    }
                });
    }

    private static KspChristmasLetter.Snapshot scan(Widget[] roots, Map<Integer, Widget> components) {
        Client client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
                (instance, method, args) -> {
                    if ("getWidgetRoots".equals(method.getName())) return roots;
                    if ("getWidget".equals(method.getName())) return components.get((Integer) args[0]);
                    throw new UnsupportedOperationException(method.getName());
                });
        return KspChristmasLetter.scan(client);
    }

    public static void main(String[] args) {
        int rootId = InterfaceID.MessagescrollHandwriting.ROOT_MODEL0;
        int closeId = InterfaceID.MessagescrollHandwriting.MESSAGESCROLL_HANDWRITING_CLOSE_BUTTON;
        int group = rootId >>> 16;
        Rectangle closeBounds = new Rectangle(450, 30, 20, 20);
        Widget close = widget(closeId, "", null, closeBounds);
        Widget body = widget(rootId + 1, "Letter from Santa", null, null);
        Widget root = widget(rootId, "", null, null, body);
        Widget unrelated = widget(999 << 16, "", new String[]{"Close"}, new Rectangle(20, 20, 20, 20));
        KspChristmasLetter.Snapshot open = scan(new Widget[]{root, unrelated}, Map.of(rootId, root, closeId, close));
        KspChristmasLetter.Snapshot closed = scan(new Widget[]{unrelated}, Map.of());
        check(open.uniqueLetter(false).group == group, "Recognise an already-open Santa letter");
        check(open.get(group).closeId == closeId && closeBounds.equals(open.get(group).closeBounds),
                "Use the actual reader close component, never an unrelated Close widget");
        KspChristmasLetter tracker = new KspChristmasLetter();
        tracker.readRequested();
        check(tracker.observe(closed, 1000) == KspChristmasLetter.Decision.WAIT, "Read dispatch alone is not confirmation");
        check(tracker.observe(open, 1300) == KspChristmasLetter.Decision.WAIT, "Observe the opened document first");
        check(tracker.observe(open, 1900) == KspChristmasLetter.Decision.CLOSE, "Close the identified reader");
        tracker.closeDispatched(1900);
        check(tracker.observe(open, 2200) == KspChristmasLetter.Decision.WAIT, "Do not spam the action");
        check(tracker.observe(closed, 2500) == KspChristmasLetter.Decision.WAIT, "Wait for stable closure");
        check(tracker.observe(null, 2800) == KspChristmasLetter.Decision.WAIT, "Unknown snapshot cannot prove closure");
        check(tracker.observe(closed, 3100) == KspChristmasLetter.Decision.WAIT, "Restart the closure timer");
        check(tracker.observe(closed, 3700) == KspChristmasLetter.Decision.COMPLETE, "Advance after the reader stays closed");

        // A generic reader with different content is eligible only after our Read dispatch.
        Widget generic = widget(rootId, "Unrelated note", null, null);
        KspChristmasLetter.Snapshot genericOpen = scan(new Widget[]{generic}, Map.of(rootId, generic, closeId, close));
        check(genericOpen.uniqueLetter(false) == null, "Do not claim pre-existing unrelated reader");
        check(genericOpen.uniqueLetter(true).group == group, "Recognise newly opened supported reader after Read");

        int customGroup = 998;
        Widget customClose = widget((customGroup << 16) + 1, "", new String[]{"Close"}, closeBounds);
        Widget customReader = widget(customGroup << 16, "Christmas presents from Santa", null, null, customClose);
        KspChristmasLetter.Snapshot custom = scan(new Widget[]{customReader, unrelated}, Map.of());
        check(custom.uniqueLetter(false).group == customGroup, "Custom Santa reader with scoped Close action");
        tracker.reset();
        tracker.observe(custom, 4000);
        for (long now : new long[]{4600, 5800, 7000}) {
            check(tracker.observe(custom, now) == KspChristmasLetter.Decision.CLOSE, "Bounded close retry");
            tracker.closeDispatched(now);
        }
        check(tracker.observe(custom, 8200) == KspChristmasLetter.Decision.REVIEW, "Stop after three failed closes");
        // Exact player-inspected 220:16: a visible parchment X with no actions or listener.
        int messageRootId = InterfaceID.Messagescroll.ROOT_MODEL0;
        int parchmentId = InterfaceID.Messagescroll.ROOT_GRAPHIC16;
        int conventionalId = InterfaceID.Messagescroll.MESSAGESCROLL_CLOSE_BUTTON;
        check(parchmentId == 14417936 && (parchmentId >>> 16) == 220, "Player-confirmed packed ID");
        check(SpriteID.WINDOW_CLOSE_BUTTON_PARCHMENT == 537, "Player-confirmed sprite");
        Rectangle parchmentBounds = new Rectangle(442, 30, 26, 23);
        Widget messageRoot = widget(messageRootId, "I see", null, null);
        Widget parchment = widgetWithSprite(parchmentId, "", null, parchmentBounds, 537, false);
        Widget hiddenClose = widgetWithSprite(conventionalId, "", null, closeBounds, -1, true);
        KspChristmasLetter.Snapshot actualLayout = scan(new Widget[]{messageRoot, parchment, unrelated},
                Map.of(messageRootId, messageRoot, parchmentId, parchment, conventionalId, hiddenClose));
        check(actualLayout.hasConfirmedParchmentLayout(), "Recognise the player-confirmed letter layout");
        check(actualLayout.uniqueLetter(false) == null, "Layout alone is not semantic proof on an unrelated reader");
        check(actualLayout.uniqueLetter(true).closeId == parchmentId
                        && actualLayout.get(220).closeBounds.equals(parchmentBounds),
                "Use visible standalone X even without actions and while the conventional close is hidden");
        tracker.reset();
        tracker.readRequested();
        check(tracker.observe(actualLayout, 9000) == KspChristmasLetter.Decision.WAIT, "Observe actual letter");
        check(tracker.observe(actualLayout, 9600) == KspChristmasLetter.Decision.CLOSE,
                "Dispatch exact screenshot close graphic");
        tracker.closeDispatched(9600);
        check(tracker.observe(closed, 9900) == KspChristmasLetter.Decision.WAIT, "Require closure evidence");
        check(tracker.observe(closed, 10500) == KspChristmasLetter.Decision.COMPLETE,
                "Proceed to presents after the confirmed reader closes");
        Widget hovered = widgetWithSprite(parchmentId, "", null, parchmentBounds, 538, false);
        check(scan(new Widget[]{messageRoot, hovered}, Map.of(messageRootId, messageRoot, parchmentId, hovered))
                        .get(220).closeId == parchmentId, "Accept the hovered parchment X");
        Widget incorrect = widgetWithSprite(parchmentId, "", null, parchmentBounds, 999, false);
        check(scan(new Widget[]{messageRoot, incorrect}, Map.of(messageRootId, messageRoot, parchmentId, incorrect))
                        .get(220).closeBounds == null, "Reject a changed or unrelated sprite");
        Widget standard = widget(conventionalId, "", null, closeBounds);
        check(scan(new Widget[]{messageRoot, parchment, standard},
                Map.of(messageRootId, messageRoot, parchmentId, parchment, conventionalId, standard))
                        .get(220).closeId == conventionalId, "Prefer the visible standard close component");
        System.out.println("PASS Christmas letter opening, exact 220:16 parchment close, stable closure, recovery and retries");
    }
}
