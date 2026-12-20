package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;

/** Cooperative AIO Fighter hand-off across separately loaded KSP units. Never disables plugins. */
final class PvpCompanionHandoff
{
    private static final String FIGHTER_PLUGIN="net.runelite.client.plugins.microbot.kspaiofighter.KspAioFighterPlugin";
    private static final String FIGHTER_SCRIPT="net.runelite.client.plugins.microbot.kspaiofighter.KspAioFighterScript";
    private static final long QUIET_NS=TimeUnit.MILLISECONDS.toNanos(1800);
    private final PluginManager manager;
    private Plugin requestedPlugin;
    private long nextRequest, quietUntil;
    private boolean wasBusy;

    PvpCompanionHandoff(PluginManager manager){this.manager=manager;}

    void reset(){requestedPlugin=null;nextRequest=0;quietUntil=0;wasBusy=false;}

    static boolean fighterScript(String name){return FIGHTER_SCRIPT.equals(name);}

    private boolean legacyRunning()
    {
        try {
            return Microbot.getActiveScripts().stream().anyMatch(s->s!=null&&fighterScript(s.getClass().getName())&&s.isRunning());
        } catch(RuntimeException|LinkageError ex){return false;}
    }

    private Plugin activePlugin()
    {
        if(manager==null)return null;
        for(Plugin p:manager.getPlugins())
            if(p!=null&&FIGHTER_PLUGIN.equals(p.getClass().getName())&&manager.isPluginActive(p))return p;
        return null;
    }

    boolean busy()
    {
        Plugin p=activePlugin();
        if(p!=null)try {
            return Boolean.TRUE.equals(p.getClass().getMethod("isPvpBuilderBusy").invoke(p))||legacyRunning();
        } catch(ReflectiveOperationException|RuntimeException ex){return legacyRunning();}
        return legacyRunning();
    }

    /** Called only when the builder needs exclusive movement or its own combat trainer. */
    String block(boolean requestStop)
    {
        long now=System.nanoTime();
        Plugin p=activePlugin();
        if(busy()) {
            wasBusy=true;quietUntil=now+QUIET_NS;
            if(p==null)return "Stop KSP AIO Fighter before continuing.";
            try {
                Method stop=p.getClass().getMethod("requestPvpBuilderHandoff");
                if(requestStop&&(requestedPlugin!=p||now-nextRequest>=0)) {
                    requestedPlugin=p;nextRequest=now+TimeUnit.SECONDS.toNanos(2);
                    stop.invoke(p);
                }
                return requestStop?"Waiting for KSP AIO Fighter to stop":"Stop KSP AIO Fighter before continuing.";
            } catch(ReflectiveOperationException|RuntimeException ex) {
                return "Stop KSP AIO Fighter (update it for automatic hand-off).";
            }
        }
        if(wasBusy&&now-quietUntil<0)return "Waiting for the fighter's walker to release";
        wasBusy=false;requestedPlugin=null;return "";
    }
}
