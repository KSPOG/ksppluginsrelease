package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import net.runelite.api.Client;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.microbot.questhelper.QuestHelperPlugin;
import net.runelite.client.plugins.microbot.questhelper.questhelpers.QuestHelper;
import net.runelite.client.plugins.microbot.questhelper.steps.DetailedQuestStep;
import net.runelite.client.plugins.microbot.questhelper.steps.QuestStep;

/** Read-only bridge inspired by Microbot Hub's droefficientwalker QuestHelperBridge. */
final class PvpQuestHelperBridge {
    private PvpQuestHelperBridge(){}
    static PvpTask.Waypoint resolve(PluginManager manager,Client client,PvpTask task){
        if(client.getTopLevelWorldView()==null||client.getTopLevelWorldView().isInstance())
            throw new IllegalStateException("Leave the instance before using quest step travel.");
        for(Plugin p:manager.getPlugins())if(p instanceof QuestHelperPlugin&&manager.isPluginActive(p)){
            QuestHelper selected=((QuestHelperPlugin)p).getSelectedQuest();
            if(selected==null||selected.getQuest()==null)break;
            String name=selected.getQuest().getName();
            if(!normalize(name).equals(normalize(task.quest.getName()))&&!normalize(name).equals(normalize(task.name)))
                throw new IllegalStateException("Select the same quest in Quest Helper first.");
            QuestStep current=selected.getCurrentStep();
            QuestStep step=current==null?null:current.getActiveStep();
            if(!(step instanceof DetailedQuestStep))break;
            DetailedQuestStep detail=(DetailedQuestStep)step;
            WorldPoint point=detail.getDefinedPoint()==null?null:detail.getDefinedPoint().getWorldPoint();
            if(point==null)break;
            return new PvpTask.Waypoint("Quest Helper: "+task.name,point.getX(),point.getY(),point.getPlane(),3);
        }
        throw new IllegalStateException("Open the matching Quest Helper quest and select a step with a destination.");
    }
    private static String normalize(String s){return s==null?"":s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]","");}
}
