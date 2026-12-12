package net.runelite.client.plugins.microbot.KSPGELooter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Script;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Temporarily suspends active Microbot script workers while GE loot is eligible.
 *
 * The shared Microbot pause gate is still the primary mechanism. Some plugin
 * workers do not inspect that gate, so suspend only their own active Script
 * scheduler, and resume only schedulers this coordinator actually suspended.
 *
 * Neither a RuneLite plugin nor its configuration is disabled or restarted.
 */
final class KSPGELooterPriorityPlugins
{
    private static final Logger log = LoggerFactory.getLogger(KSPGELooterPriorityPlugins.class);
    private final PluginManager pluginManager;
    private final Plugin looter;
    private final Map<Script, Boolean> suspended = new IdentityHashMap<>();
    private boolean active;

    KSPGELooterPriorityPlugins(PluginManager pluginManager, Plugin looter)
    {
        this.pluginManager = pluginManager;
        this.looter = looter;
    }

    synchronized void acquire()
    {
        if (pluginManager == null) return;
        active = true;
        Collection<Plugin> plugins = pluginManager.getPlugins();
        if (plugins == null) return;
        for (Plugin plugin : plugins)
        {
            if (plugin == null || plugin == looter || !pluginManager.isPluginEnabled(plugin)) continue;
            try
            {
                if (!pluginManager.isActive(plugin)) continue;
                for (Field field : scriptFields(plugin.getClass()))
                {
                    Script script = readScript(field, plugin);
                    if (script == null || suspended.containsKey(script) || !script.isRunning()) continue;

                    // A running plugin script can have an independent scheduler. Suspend
                    // its executor without destroying the plugin or resetting its state.
                    if (pauseScript(script))
                    {
                        suspended.put(script, Boolean.TRUE);
                        log.info("GE Looter priority suspended script={} plugin={}",
                                script.getClass().getName(), plugin.getClass().getName());
                    }
                }
            }
            catch (RuntimeException ex)
            {
                log.warn("GE Looter priority could not inspect plugin {}", plugin.getClass().getName(), ex);
            }
        }
    }

    synchronized void release()
    {
        if (!active && suspended.isEmpty()) return;
        active = false;
        for (Script script : new ArrayList<>(suspended.keySet()))
        {
            try
            {
                resumeScript(script);
            }
            catch (RuntimeException ex)
            {
                log.warn("GE Looter priority could not resume script {}", script.getClass().getName(), ex);
            }
        }
        suspended.clear();
    }

    private static List<Field> scriptFields(Class<?> type)
    {
        List<Field> fields = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass())
        {
            for (Field field : current.getDeclaredFields())
            {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                try
                {
                    field.setAccessible(true);
                    fields.add(field);
                }
                catch (RuntimeException ex)
                {
                    log.debug("Priority cannot access plugin field {}", field.getName(), ex);
                }
            }
        }
        return fields;
    }

    private static Script readScript(Field field, Plugin plugin)
    {
        try
        {
            Object value = field.get(plugin);
            return value instanceof Script ? (Script) value : null;
        }
        catch (IllegalAccessException | RuntimeException ex) { return null; }
    }

    private static boolean pauseScript(Script script)
    {
        // Not every Microbot build exposes a per-script pause API. Avoid
        // terminating the Script scheduler: shutdown would lose run state.
        try
        {
            Method pause = script.getClass().getMethod("pause");
            // Only lease an explicitly paired pause/resume contract.
            script.getClass().getMethod("resume");
            pause.invoke(script);
            return true;
        }
        catch (NoSuchMethodException unavailable)
        {
            // Shared Microbot pauseAllScripts still handles ordinary Script.run()
            // callers. No universal per-script pause API is assumed.
            return false;
        }
        catch (ReflectiveOperationException ex)
        {
            log.warn("Script pause rejected for {}", script.getClass().getName(), ex);
            return false;
        }
    }

    private static void resumeScript(Script script)
    {
        try
        {
            Method method = script.getClass().getMethod("resume");
            method.invoke(script);
        }
        catch (NoSuchMethodException unavailable)
        {
            log.warn("Script {} exposes pause without resume", script.getClass().getName());
        }
        catch (ReflectiveOperationException ex)
        {
            log.warn("Script resume rejected for {}", script.getClass().getName(), ex);
        }
    }
}
