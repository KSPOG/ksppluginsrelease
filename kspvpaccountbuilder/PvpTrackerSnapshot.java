package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.ItemContainer;
import net.runelite.api.ItemID;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.VarPlayer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.config.ConfigManager;

/** Client-thread-only observations. Nothing here issues a game action. */
final class PvpTrackerSnapshot {
    private static final String PROFILE_ID="trackerProfileIdV1";
    private static final Gson JSON=new GsonBuilder().serializeNulls().create();
    private static final Skill[] SKILLS={Skill.STRENGTH,Skill.RANGED,Skill.MAGIC,Skill.HITPOINTS,Skill.ATTACK,Skill.DEFENCE,Skill.PRAYER};
    private String accountKey,anonymousId;
    private final PvpTrackerItems items=new PvpTrackerItems();
    private final PvpTrackerItems.Bank bankCache=new PvpTrackerItems.Bank();
    private final PvpQuestObservations questJournal=new PvpQuestObservations();

    synchronized void reset(){accountKey=null;anonymousId=null;bankCache.reset();items.reset();questJournal.reset();}

    private static String skillKey(Skill skill){return skill.name().toLowerCase(Locale.ROOT);}
    private static boolean uuid(String value){return value!=null&&value.matches("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}");}
    private static Integer coins(ItemContainer container){
        try{return container==null?null:Math.max(0,container.count(ItemID.COINS_995));}
        catch(RuntimeException|LinkageError unavailable){return null;}
    }
    private static ItemContainer container(Client client,InventoryID id){
        try{return client.getItemContainer(id);}
        catch(RuntimeException|LinkageError unavailable){return null;}
    }
    private List<PvpTrackerItems.Entry> observe(Client client,ItemContainer container){
        try{return items.capture(container,client::getItemDefinition);}
        catch(RuntimeException|LinkageError unavailable){return null;}
    }
    private static Integer questPoints(Client client){
        try {int value=client.getVarpValue(VarPlayer.QUEST_POINTS);return value>=0?value:null;}
        catch(RuntimeException|LinkageError unavailable){return null;}
    }

    synchronized String capture(Client client,ConfigManager config,String profile,Map<Skill,Integer> baseline,KspPvpAccountBuilderPlugin.View guard){
        if(client.getGameState()!=GameState.LOGGED_IN||client.getLocalPlayer()==null||profile==null||profile.isBlank()||!profile.equals(config.getRSProfileKey())){reset();return null;}
        if(!profile.equals(accountKey)){
            reset();accountKey=profile;
            String stored=config.getRSProfileConfiguration(PvpBuildConfig.GROUP,PROFILE_ID);
            if(stored==null){config.setRSProfileConfiguration(PvpBuildConfig.GROUP,PROFILE_ID,UUID.randomUUID().toString());stored=config.getRSProfileConfiguration(PvpBuildConfig.GROUP,PROFILE_ID);}
            if(!uuid(stored)){reset();return null;}anonymousId=stored;
        }
        Map<String,Object> skills=new LinkedHashMap<>();
        for(Skill skill:SKILLS){int level=client.getRealSkillLevel(skill),xp=client.getSkillExperience(skill);if(level<1||level>99||xp<0||xp>Experience.MAX_SKILL_XP)return null;skills.put(skillKey(skill),Map.of("level",level,"xp",xp));}
        // Include all actual skills (not the synthetic OVERALL value).
        for(Skill skill:Skill.values()){
            if(skill==Skill.OVERALL||skills.containsKey(skillKey(skill)))continue;
            try {
                int level=client.getRealSkillLevel(skill),xp=client.getSkillExperience(skill);
                if(level>=1&&level<=99&&xp>=0&&xp<=Experience.MAX_SKILL_XP)
                    skills.put(skillKey(skill),Map.of("level",level,"xp",xp));
            }catch(RuntimeException|LinkageError unavailable){/* optional skill data */}
        }
        ItemContainer inventory=container(client,InventoryID.INVENTORY);
        List<PvpTrackerItems.Entry> inventoryItems=observe(client,inventory);
        List<PvpTrackerItems.Entry> equipmentItems=observe(client,container(client,InventoryID.EQUIPMENT));
        Widget bank=client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        boolean bankOpen=bank!=null&&!bank.isHidden();
        if(bankOpen){
            ItemContainer container=container(client,InventoryID.BANK);
            List<PvpTrackerItems.Entry> observed=observe(client,container);
            bankCache.observe(observed,coins(container),System.currentTimeMillis());
        }
        Map<String,Integer> bases=new LinkedHashMap<>();if(PvpXpBaseline.valid(baseline))for(Skill skill:PvpXpBaseline.PROTECTED)bases.put(skillKey(skill),baseline.get(skill));
        Map<String,Object> result=new LinkedHashMap<>();result.put("version",1);result.put("loggedIn",true);result.put("profileId",anonymousId);result.put("observedAt",System.currentTimeMillis());result.put("skills",skills);result.put("xpRates",PvpTrackerXpRates.capture(skills));result.put("baseline",bases);
        result.put("inventoryCoins",coins(inventory));result.put("bankCoins",bankCache.coins());result.put("bankObservedAt",bankCache.observedAt());
        result.put("inventoryItems",inventoryItems);result.put("equipmentItems",equipmentItems);result.put("bankItems",bankCache.entries());result.put("bankOpen",bankOpen);questJournal.refresh(System.currentTimeMillis(),q->q.getState(client));
        Map<String,String> questStates=questJournal.states();
        String sun=questStates.get(Quest.CHILDREN_OF_THE_SUN.name());
        result.put("childrenOfSun",sun==null?null:QuestState.FINISHED.name().equals(sun));
        result.put("quests",questStates);result.put("questPoints",questPoints(client));result.put("questObservedAt",questJournal.observedAt());
        result.put("membersWorld",client.getWorldType().contains(WorldType.MEMBERS));result.put("combat",client.getLocalPlayer().getCombatLevel());
        result.put("guard",Map.of("style",guard.style,"risk",guard.risk,"retaliation",guard.retaliation,"blocked",guard.blockedClicks));
        // Profile keys/usernames, credentials, and other client data are never serialized.
        return JSON.toJson(result);
    }
}
