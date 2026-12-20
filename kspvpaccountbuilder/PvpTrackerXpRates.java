package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.google.inject.Binding;
import com.google.inject.Injector;
import com.google.inject.Key;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.Skill;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;
import net.runelite.client.plugins.xptracker.XpTrackerService;

/** Optional read-only access to the client's own XP Tracker, not a second rate estimator. */
final class PvpTrackerXpRates {
    private static final String IMPLEMENTATION="net.runelite.client.plugins.xptracker.XpTrackerServiceImpl";

    private PvpTrackerXpRates(){}

    static Map<String,Integer> capture(Map<String,?> observedSkills){
        try {
            PluginManager manager=Microbot.getPluginManager();
            if(manager!=null){
                for(Plugin plugin:manager.getActivePlugins()){
                    if(plugin instanceof XpTrackerPlugin){
                        return read(resolve(plugin.getInjector()),observedSkills);
                    }
                }
            }
        }catch(RuntimeException|LinkageError unavailable){/* optional integration; never interrupt the guard */}
        return Map.of();
    }

    /** The core tracking plugin's injector already has its injected service implementation.
     * Use existing bindings only: no mandatory plugin dependency, no private field access,
     * no instantiation of a new XP Tracker plugin and no service if XP Tracker is inactive.
     */
    static XpTrackerService resolve(Injector injector){
        if(injector==null)return null;
        try {
            Binding<XpTrackerService> binding=injector.getExistingBinding(Key.get(XpTrackerService.class));
            if(binding!=null)return binding.getProvider().get();
            // The core plugin binds the implementation internally (the public interface
            // binding is normally exported only to plugins declaring a dependency).
            Class<?> type=Class.forName(IMPLEMENTATION,false,XpTrackerPlugin.class.getClassLoader());
            if(!XpTrackerService.class.isAssignableFrom(type))return null;
            Binding<?> internal=injector.getExistingBinding(Key.get(type));
            if(internal==null)return null;
            Object service=internal.getProvider().get();
            return service instanceof XpTrackerService?(XpTrackerService)service:null;
        }catch(ClassNotFoundException|RuntimeException|LinkageError unavailable){return null;}
    }

    static Map<String,Integer> read(XpTrackerService service,Map<String,?> observedSkills){
        Map<String,Integer> rates=new LinkedHashMap<>();
        if(service==null)return rates;
        for(Skill skill:Skill.values()){
            String key=skill.name().toLowerCase(Locale.ROOT);
            if(skill==Skill.OVERALL||!observedSkills.containsKey(key))continue;
            try {
                int rate=service.getXpHr(skill);
                if(rate>=0)rates.put(key,rate);
            }catch(RuntimeException|LinkageError unavailable){/* omit only the unavailable rate */}
        }
        return rates;
    }
}
