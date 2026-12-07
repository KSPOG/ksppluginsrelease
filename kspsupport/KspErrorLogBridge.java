package net.runelite.client.plugins.microbot.kspsupport;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import org.slf4j.LoggerFactory;

import java.util.Collection;

/** Bridges attributed Logback INFO/WARN/ERROR events into the KSP debug console. */
final class KspErrorLogBridge extends AppenderBase<ILoggingEvent>
{
    private static final String INTERNAL_LOGGER = "KSP.RuntimeDebug";
    private static final int MAX_STACK = 12_000;

    private final PluginManager pluginManager;
    private final KspDebugPanel panel;
    private Logger root;

    KspErrorLogBridge(PluginManager pluginManager, KspDebugPanel panel)
    {
        this.pluginManager = pluginManager;
        this.panel = panel;
        setName("KSP-Debug-Bridge");
    }

    void attach()
    {
        if (isStarted()) return;
        root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        setContext(root.getLoggerContext());
        start();
        root.addAppender(this);
    }

    void detach()
    {
        if (root != null) root.detachAppender(this);
        stop();
        root = null;
    }

    @Override
    protected void append(ILoggingEvent e)
    {
        try
        {
            if (panel == null || e == null || INTERNAL_LOGGER.equals(e.getLoggerName())) return;
            Level level = e.getLevel();
            if (!Level.ERROR.equals(level) && !Level.WARN.equals(level) && !Level.INFO.equals(level)) return;

            String plugin = matchPlugin(e);
            if (!Level.ERROR.equals(level) && plugin == null) return;
            if (plugin == null) plugin = "Client";

            StringBuilder msg = new StringBuilder("log | plugin=").append(plugin)
                    .append(" | logger=").append(e.getLoggerName())
                    .append(" | message=").append(e.getFormattedMessage());

            IThrowableProxy t = e.getThrowableProxy();
            if (t != null)
            {
                String stack = ThrowableProxyUtil.asString(t);
                if (stack.length() > MAX_STACK) stack = stack.substring(0, MAX_STACK) + "\n... stack trace truncated";
                msg.append('\n').append(stack);
            }

            panel.append(level.levelStr, msg.toString());
        }
        catch (Throwable ignored) { }
    }

    private String matchPlugin(ILoggingEvent event)
    {
        Collection<Plugin> plugins = pluginManager == null ? null : pluginManager.getPlugins();
        if (plugins == null) return null;

        String logger = event.getLoggerName() == null ? "" : event.getLoggerName();
        IThrowableProxy proxy = event.getThrowableProxy();
        String stack = proxy == null ? "" : ThrowableProxyUtil.asString(proxy);

        Plugin best = null;
        int bestScore = -1;
        for (Plugin p : plugins)
        {
            if (p == null || p instanceof KspSupportPlugin) continue;
            String cls = p.getClass().getName();
            int dot = cls.lastIndexOf('.');
            if (dot < 0) continue;
            String pkg = cls.substring(0, dot);
            // Prefer exact logger ownership over package and exception-stack matches.
            int score = logger.equals(cls) || logger.startsWith(cls + "$") ? 100000 + cls.length()
                    : logger.startsWith(pkg + ".") ? 10000 + pkg.length()
                    : stack.contains(cls) ? 1000 + cls.length()
                    : stack.contains(pkg + ".") ? pkg.length() : -1;
            // Do not attribute generic client-wide package logs to an arbitrary plugin.
            if (score >= 0 && (logger.equals(cls) || logger.startsWith(cls + "$")
                    || stack.contains(cls) || (!pkg.equals("net.runelite.client.plugins")
                    && !pkg.equals("net.runelite.client.plugins.microbot"))))
            {
                if (score > bestScore)
                {
                    best = p;
                    bestScore = score;
                }
            }
        }
        return best == null ? null : name(best);
    }

    private static String name(Plugin p)
    {
        PluginDescriptor d = p.getClass().getAnnotation(PluginDescriptor.class);
        return d == null || d.name() == null || d.name().isEmpty() ? p.getClass().getSimpleName() : d.name();
    }
}
