package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;

/** Bounded client-thread quest-journal scan: never run hundreds of client scripts in one tick. */
final class PvpQuestObservations {
    private static final Quest[] JOURNAL=Quest.values();
    private static final int BATCH=16;
    private static final long INTERVAL=500;
    private final Map<String,String> states=new LinkedHashMap<>();
    private int index;
    private long nextAt,observedAt;

    void reset(){states.clear();index=0;nextAt=0;observedAt=0;}

    void refresh(long now,Function<Quest,QuestState> read) {
        if(now<nextAt)return;
        nextAt=now+INTERVAL;
        // The Varlamore access quest is a sprint gate and is observed in the first batch.
        update(Quest.CHILDREN_OF_THE_SUN,read);
        for(int i=0;i<BATCH&&i<JOURNAL.length;i++){
            update(JOURNAL[index],read);
            index=(index+1)%JOURNAL.length;
        }
        observedAt=now;
    }

    private void update(Quest quest,Function<Quest,QuestState> read){
        try {
            QuestState state=read.apply(quest);
            if(state!=null)states.put(quest.name(),state.name());
            else states.remove(quest.name());
        }catch(RuntimeException|LinkageError unavailable){
            // Do not convert an unavailable journal result to NOT_STARTED.
            states.remove(quest.name());
        }
    }

    Map<String,String> states(){return Map.copyOf(states);}
    Long observedAt(){return observedAt==0?null:observedAt;}
}
