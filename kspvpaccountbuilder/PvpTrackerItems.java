package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;

/** Read-only, exact-ID container snapshots. Empty and unobserved are deliberately distinct. */
final class PvpTrackerItems {
    static final class Entry {
        final int id;
        final String name;
        final long quantity;
        final Boolean noted, geTradeable;

        Entry(int id, String name, long quantity, Boolean noted, Boolean geTradeable) {
            this.id=id; this.name=name; this.quantity=quantity; this.noted=noted; this.geTradeable=geTradeable;
        }
    }

    private final Map<Integer,Entry> metadata=new HashMap<>();

    void reset(){metadata.clear();}

    List<Entry> capture(ItemContainer container,IntFunction<ItemComposition> definitions) {
        return container==null?null:aggregate(container.getItems(),definitions);
    }

    List<Entry> aggregate(Item[] items,IntFunction<ItemComposition> definitions) {
        if(items==null)return null;
        Map<Integer,Long> totals=new LinkedHashMap<>();
        for(Item item:items) {
            if(item==null||item.getId()<=0||item.getQuantity()<=0)continue;
            totals.merge(item.getId(),(long)item.getQuantity(),Long::sum);
        }
        List<Entry> observed=new ArrayList<>(totals.size());
        for(Map.Entry<Integer,Long> total:totals.entrySet()) {
            int id=total.getKey();
            Entry info=metadata.get(id);
            if(info==null){
                try {
                    ItemComposition definition=definitions.apply(id);
                    if(definition!=null) {
                        String name=definition.getMembersName();
                        if(name==null||name.isBlank()||"null".equalsIgnoreCase(name))name=definition.getName();
                        if(name!=null&&!name.isBlank()&&!"null".equalsIgnoreCase(name)){
                            info=new Entry(id,name,0,definition.getNote()!=-1,definition.isGeTradeable());
                            metadata.put(id,info);
                        }
                    }
                }catch(RuntimeException|LinkageError unavailable){/* keep ID and count, retry metadata later */}
            }
            if(info==null)info=new Entry(id,"Item #"+id,0,null,null);
            observed.add(new Entry(id,info.name,total.getValue(),info.noted,info.geTradeable));
        }
        return List.copyOf(observed);
    }

    static final class Bank {
        private List<Entry> entries;
        private Integer coins;
        private Long observedAt;

        void observe(List<Entry> items,Integer balance,long timestamp) {
            if(items==null||balance==null)return;
            entries=List.copyOf(items);coins=balance;observedAt=timestamp;
        }
        List<Entry> entries(){return entries;}
        Integer coins(){return coins;}
        Long observedAt(){return observedAt;}
        void reset(){entries=null;coins=null;observedAt=null;}
    }
}
