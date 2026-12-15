package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public final class SidebarLifecycleTest {
    private static Object field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static <T extends Component> T find(Container parent, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) return type.cast(child);
            if (child instanceof Container) {
                T match = find((Container) child, type);
                if (match != null) return match;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        StandaloneFlipperScript script = new StandaloneFlipperScript(null,
                new StandaloneFlipperConfig() {});
        AtomicInteger requests = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            try {
                StandaloneFlipperPanel panel = new StandaloneFlipperPanel(script, () -> {
                    requests.incrementAndGet();
                    script.requestDashboard();
                });
                Timer timer = (Timer) field(panel, "refresh");
                try {
                    assert !timer.isRunning();
                    assert timer.isCoalesce();
                    assert timer.getDelay() == 1000;
                    JTextArea accounting = (JTextArea) field(panel, "accounting");
                    JTextArea positions = (JTextArea) field(panel, "positions");
                    assert accounting.getText().contains("Inventory: Unavailable");
                    assert accounting.getText().contains("Available to trade: Unavailable");
                    assert positions.getText().contains("Occupied / free: Unavailable");
                    assert !accounting.isEditable();
                    javax.swing.JToggleButton disclosure = find(accounting.getParent(), javax.swing.JToggleButton.class);
                    assert disclosure != null;
                    assert disclosure.isSelected();
                    assert accounting.isVisible();
                    disclosure.doClick(0);
                    assert !disclosure.isSelected();
                    assert !accounting.isVisible();
                    assert disclosure.getAccessibleContext().getAccessibleDescription().equals("Collapsed");
                    disclosure.doClick(0);
                    assert disclosure.isSelected();
                    assert accounting.isVisible();
                    assert disclosure.getAccessibleContext().getAccessibleDescription().equals("Expanded");
                    assert accounting.getText().contains("Managed exposure: Unavailable");
                    assert accounting.getText().contains("Unresolved value: Unavailable");
                    assert accounting.getText().contains("Capital utilization: Unavailable");
                    assert accounting.getText().contains("Committed: Unavailable");
                    assert positions.getText().contains("Recovery holds: Unavailable");
                    Field verified = StandaloneFlipperScript.class.getDeclaredField("presentationVerified");
                    verified.setAccessible(true);
                    Field coins = StandaloneFlipperScript.class.getDeclaredField("availableCoins");
                    coins.setAccessible(true);
                    coins.setInt(script, 123456);
                    java.lang.reflect.Method update = StandaloneFlipperPanel.class.getDeclaredMethod("update");
                    update.setAccessible(true);
                    Field running = StandaloneFlipperScript.class.getDeclaredField("running");
                    running.setAccessible(true);
                    running.setBoolean(script, true);
                    java.lang.reflect.Method publish = StandaloneFlipperScript.class.getDeclaredMethod("publishPresentation");
                    publish.setAccessible(true);
                    java.lang.reflect.Method invalidate = StandaloneFlipperScript.class.getDeclaredMethod("invalidatePresentation");
                    invalidate.setAccessible(true);
                    verified.setBoolean(script, true);
                    publish.invoke(script);
                    update.invoke(panel);
                    assert accounting.getText().contains("Inventory: 123,456 GP");
                    invalidate.invoke(script);
                    update.invoke(panel);
                    assert !accounting.getText().contains("123,456");
                    assert accounting.getText().contains("Inventory: Unavailable");
                    assert accounting.getText().contains("Committed: Unavailable");
                    assert positions.getText().contains("Recovery holds: Unavailable");
                    JButton open = find(panel, JButton.class);
                    assert open != null;
                    assert open.getText().equals("Open Advanced Dashboard");
                    open.doClick(0);
                    assert requests.get() == 1;
                    assert ((AtomicBoolean) field(script, "dashboardRequested")).get();
                    java.lang.reflect.Method visibility = StandaloneFlipperScript.class.getDeclaredMethod("refreshDashboardVisibility");
                    visibility.setAccessible(true);
                    visibility.invoke(script);
                    assert ((AtomicBoolean) field(script, "dashboardRequested")).get();
                    assert !(Boolean) field(script, "showing");
                    Field showing = StandaloneFlipperScript.class.getDeclaredField("showing");
                    showing.setAccessible(true);
                    Field account = StandaloneFlipperScript.class.getDeclaredField("account");
                    account.setAccessible(true);
                    account.set(script, "verified-account");
                    Class<?> viewType = java.util.Arrays.stream(StandaloneFlipperScript.class.getDeclaredClasses())
                            .filter(type -> type.getSimpleName().equals("View")).findFirst().orElseThrow();
                    java.lang.reflect.Constructor<?> constructor = viewType.getDeclaredConstructor();
                    constructor.setAccessible(true);
                    Object view = constructor.newInstance();
                    Field name = viewType.getDeclaredField("name");
                    name.setAccessible(true);
                    name.set(view, "verified-account");
                    java.lang.reflect.Method verifySnapshot = StandaloneFlipperScript.class.getDeclaredMethod("verifyPresentationSnapshot", viewType);
                    verifySnapshot.setAccessible(true);
                    verified.setBoolean(script, true);
                    showing.setBoolean(script, true);
                    for (int i = 0; i < 10; i++) verifySnapshot.invoke(script, view);
                    assert verified.getBoolean(script);
                    assert showing.getBoolean(script);
                    verifySnapshot.invoke(script, new Object[] {null});
                    assert !verified.getBoolean(script);
                    assert !showing.getBoolean(script);
                    assert ((AtomicBoolean) field(script, "dashboardRequested")).get();
                    verifySnapshot.invoke(script, view);
                    assert !verified.getBoolean(script);
                    verified.setBoolean(script, true);
                    showing.setBoolean(script, true);
                    name.set(view, "different-account");
                    verifySnapshot.invoke(script, view);
                    assert !verified.getBoolean(script);
                    assert !showing.getBoolean(script);
                    update.invoke(panel);
                    assert accounting.getText().contains("Inventory: Unavailable");
                    assert !accounting.getText().contains("123,456");
                    History scriptHistory = (History) field(script, "history");
                    java.lang.reflect.Method authorize = StandaloneFlipperScript.class.getDeclaredMethod("authorizePresentation", viewType);
                    authorize.setAccessible(true);
                    Field blocked = StandaloneFlipperScript.class.getDeclaredField("blocked");
                    blocked.setAccessible(true);
                    name.set(view, "verified-account");
                    scriptHistory.dismiss();
                    verified.setBoolean(script, true);
                    showing.setBoolean(script, true);
                    verifySnapshot.invoke(script, new Object[] {null});
                    assert scriptHistory.dismissed();
                    assert !verified.getBoolean(script);
                    assert !showing.getBoolean(script);
                    verified.setBoolean(script, true);
                    showing.setBoolean(script, true);
                    blocked.setBoolean(script, true);
                    authorize.invoke(script, view);
                    assert !verified.getBoolean(script);
                    assert !showing.getBoolean(script);
                    assert scriptHistory.dismissed();
                    blocked.setBoolean(script, false);
                    assert field(script, "journal") == null;
                    verified.setBoolean(script, true);
                    showing.setBoolean(script, true);
                    authorize.invoke(script, view);
                    assert !verified.getBoolean(script);
                    assert !showing.getBoolean(script);
                    assert ((AtomicBoolean) field(script, "dashboardRequested")).get();
                    showing.setBoolean(script, true);
                    visibility.invoke(script);
                    assert !showing.getBoolean(script);
                    assert scriptHistory.dismissed();
                    update.invoke(panel);
                    assert accounting.getText().contains("Inventory: Unavailable");
                    assert !accounting.getText().contains("123,456");
                    scriptHistory.reopen();
                    assert !scriptHistory.dismissed();
                    panel.start();
                    assert timer.isRunning();
                    panel.start();
                    assert timer.isRunning();
                    panel.stop();
                    assert !timer.isRunning();
                } finally {
                    panel.stop();
                }
                assert StandaloneFlipperPanel.icon().getWidth() == 16;
                assert StandaloneFlipperPanel.icon().getHeight() == 16;
                History history = new History();
                assert !history.dismissed();
                history.dismiss();
                assert history.dismissed();
                history.suspendPresentation();
                assert history.dismissed();
                history.reopen();
                assert !history.dismissed();
                history.close();
                assert !history.dismissed();
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        });
        System.out.println("Native sidebar initialization, unavailable-data presentation, dashboard requests, dismissal and timer cleanup passed");
    }
}
