package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import static net.runelite.api.Quest.*;
import static net.runelite.api.ItemID.*;

/** Item checklist for the original curated quests and the expanded quest metadata. */
final class PvpQuestItems {
    private PvpQuestItems(){}
    static final class Need {
        final int id,quantity;final String name;
        Need(int id,int quantity,String name){this.id=id;this.quantity=quantity;this.name=name;}
    }
    private static Need need(int id,int amount,String name){return new Need(id,amount,name);}
    private static final Map<Quest,List<Need>> NEEDS=needsMap();
    static final Set<Integer> PRICE_IDS;
    static {
        java.util.Set<Integer> ids=new java.util.HashSet<>();
        for(List<Need> list:NEEDS.values())for(Need n:list)ids.add(n.id);
        PRICE_IDS=Set.copyOf(ids);
    }
    private static Map<Quest,List<Need>> needsMap(){
        Map<Quest,List<Need>> data=new EnumMap<>(Quest.class);
        data.put(AT_FIRST_LIGHT,List.of(need(2347,1,"Hammer")));
        data.put(A_KINGDOM_DIVIDED,List.of(need(13571,1,"Volcanic sulphur"), need(1775,1,"Molten glass"), need(13446,1,"Dark essence block")));
        data.put(A_PORCINE_OF_INTEREST,List.of(need(954,1,"Rope")));
        data.put(A_TAIL_OF_TWO_CATS,List.of(need(7585,1,"A cat"), need(4677,1,"Catspeak amulet"), need(560,5,"Death runes"), need(1897,1,"Chocolate cake"), need(1511,1,"Logs"), need(590,1,"Tinderbox"), need(1927,1,"Bucket of milk"), need(1735,1,"Shears"), need(5318,4,"Potato seeds"), need(5341,1,"Rake"), need(5343,1,"Seed dibber"), need(227,1,"Vial of water"), need(1833,1,"Desert shirt"), need(1835,1,"Desert robe")));
        data.put(BEAR_YOUR_SOUL,List.of(need(952,1,"Spade")));
        data.put(BELOW_ICE_MOUNTAIN,List.of(need(2142,1,"Cooked Meat"), need(2309,1,"Bread"), need(946,1,"Knife")));
        data.put(BENEATH_CURSED_SANDS,List.of(need(453,1,"Coal"), need(590,1,"Tinderbox"), need(2351,1,"Iron bar"), need(952,1,"Spade")));
        data.put(BIG_CHOMPY_BIRD_HUNTING,List.of(need(314,100,"Feathers"), need(946,1,"Knife"), need(1755,1,"Chisel"), need(1965,1,"Cabbage"), need(1982,1,"Tomato"), need(1957,1,"Onion"), need(1942,1,"Potato"), need(2128,1,"Equa leaves"), need(1573,1,"Doogle leaves")));
        data.put(BLACK_KNIGHTS_FORTRESS,List.of(need(1139,1,"Bronze med helm"), need(1101,1,"Iron chainbody")));
        data.put(CLIENT_OF_KOUREND,List.of(need(314,1,"Feather")));
        data.put(CONTACT,List.of(need(9805,1,"A light source"), need(590,1,"Tinderbox")));
        data.put(COOKS_ASSISTANT,List.of(need(1927,1,"Bucket of milk"), need(1944,1,"Egg"), need(1933,1,"Pot of flour")));
        data.put(CURRENT_AFFAIRS,List.of(need(973,1,"Charcoal")));
        data.put(DADDYS_HOME,List.of(need(960,10,"Plank"), need(8790,5,"Bolt of cloth"), need(8794,1,"Saw"), need(2347,1,"Hammer")));
        data.put(DEATH_TO_THE_DORGESHUUN,List.of(need(9805,1,"A light source"), need(590,1,"Tinderbox")));
        data.put(DEMON_SLAYER,List.of(need(1929,1,"Bucket of water")));
        data.put(DRUIDIC_RITUAL,List.of(need(2134,1,"Raw rat meat"), need(2136,1,"Raw bear meat"), need(2132,1,"Raw beef"), need(2138,1,"Raw chicken")));
        data.put(DWARF_CANNON,List.of(need(2347,1,"Hammer")));
        data.put(EAGLES_PEAK,List.of(need(1765,1,"Yellow dye"), need(1939,1,"Swamp tar")));
        data.put(ELEMENTAL_WORKSHOP_I,List.of(need(946,1,"Knife"), need(1733,1,"Needle"), need(1734,1,"Thread"), need(1741,1,"Leather"), need(2347,1,"Hammer"), need(453,4,"Coal")));
        data.put(ELEMENTAL_WORKSHOP_II,List.of(need(2347,1,"Hammer"), need(453,8,"Coal"), need(2887,1,"Battered Key")));
        data.put(ENLIGHTENED_JOURNEY,List.of(need(970,3,"Papyrus"), need(1759,1,"Ball of wool"), need(5418,8,"Empty sack"), need(36,1,"Unlit candle"), need(1765,1,"Yellow dye"), need(1763,1,"Red dye"), need(950,10,"Silk"), need(1923,1,"Bowl"), need(1511,10,"Logs"), need(590,1,"Tinderbox"), need(5933,12,"Willow branches")));
        data.put(FALLEN_FROM_GRACE,List.of(need(1755,1,"Chisel"), need(2347,1,"Hammer")));
        data.put(FISHING_CONTEST,List.of(need(25,1,"Red Vine Worm"), need(1550,1,"Garlic"), need(952,1,"Spade"), need(307,1,"Fishing Rod")));
        data.put(FORGETTABLE_TALE,List.of(need(6008,2,"Barley malt"), need(1929,2,"Bucket of water"), need(5343,1,"Seed dibber"), need(5341,1,"Rake"), need(1971,1,"Kebab"), need(1917,3,"Beer"), need(1913,1,"Dwarven stout"), need(1919,1,"Beer glass")));
        data.put(GERTRUDES_CAT,List.of(need(1927,1,"Bucket of milk"), need(327,1,"Raw Sardine")));
        data.put(GETTING_AHEAD,List.of(need(948,1,"Bear Fur"), need(1761,1,"Soft Clay"), need(2347,1,"Hammer"), need(960,2,"Planks"), need(1539,6,"Nails"), need(946,1,"Knife"), need(1763,1,"Red Dye"), need(1933,1,"Pot of Flour"), need(1733,1,"Needle"), need(1734,1,"Thread")));
        data.put(GOBLIN_DIPLOMACY,List.of(need(1767,1,"Blue dye"), need(1769,1,"Orange dye"), need(288,3,"Goblin mail")));
        data.put(HORROR_FROM_THE_DEEP,List.of(need(554,1,"Fire rune"), need(556,1,"Air rune"), need(555,1,"Water rune"), need(557,1,"Earth rune"), need(1775,1,"Molten glass"), need(590,1,"Tinderbox"), need(2347,1,"Hammer"), need(1539,60,"Steel nails"), need(960,2,"Plank"), need(1939,1,"Swamp tar")));
        data.put(ICTHLARINS_LITTLE_HELPER,List.of(need(590,1,"Tinderbox"), need(1519,1,"Willow logs"), need(4687,1,"Bucket of sap")));
        data.put(IMP_CATCHER,List.of(need(1474,1,"Black bead"), need(1470,1,"Red bead"), need(1476,1,"White bead"), need(1472,1,"Yellow bead")));
        data.put(IN_SEARCH_OF_KNOWLEDGE,List.of(need(11936,5,"Food")));
        data.put(LOST_CITY,List.of(need(946,1,"Knife")));
        data.put(MONKS_FRIEND,List.of(need(1937,1,"Jug of Water"), need(1511,1,"Logs")));
        data.put(MURDER_MYSTERY,List.of(need(1931,1,"Pot")));
        data.put(ONE_SMALL_FAVOUR,List.of(need(2353,4,"Steel bar"), need(2349,1,"Bronze bar"), need(2351,1,"Iron bar"), need(1755,1,"Chisel"), need(249,2,"Guam leaf"), need(251,1,"Marrentill"), need(255,1,"Harralander"), need(2347,1,"Hammer"), need(1980,1,"Empty cup"), need(1931,1,"Pot"), need(4456,1,"Bowl of hot water")));
        data.put(PANDEMONIUM,List.of(need(2347,1,"Hammer"), need(8794,1,"Saw")));
        data.put(PERILOUS_MOONS,List.of(need(233,1,"Pestle and mortar"), need(305,1,"Big fishing net"), need(946,1,"Knife"), need(954,1,"Rope")));
        data.put(PIRATES_TREASURE,List.of(need(952,1,"Spade"), need(1963,10,"Bananas")));
        data.put(PLAGUE_CITY,List.of(need(2126,1,"Dwellberries"), need(952,1,"Spade"), need(954,1,"Rope"), need(1927,1,"Bucket of milk"), need(1975,1,"Chocolate dust"), need(231,1,"Snape grass")));
        data.put(PRINCE_ALI_RESCUE,List.of(need(1761,1,"Soft clay"), need(1759,3,"Balls of wool"), need(1765,1,"Yellow dye"), need(1951,1,"Redberries"), need(592,1,"Ashes"), need(1929,1,"Bucket of water"), need(1933,1,"Pot of flour"), need(2349,1,"Bronze bar"), need(1013,1,"Pink skirt"), need(1917,3,"Beers"), need(954,1,"Rope")));
        data.put(PRYING_TIMES,List.of(need(2347,1,"Hammer"), need(2353,1,"Steel bar"), need(2325,1,"Redberry pie"), need(31986,1,"Captain's log")));
        data.put(RATCATCHERS,List.of(need(7585,1,"A non-overgrown cat"), need(1985,4,"Cheese"), need(251,1,"Marrentill"), need(235,1,"Unicorn horn dust"), need(1927,1,"Bucket of milk"), need(4677,1,"Catspeak amulet"), need(229,1,"Empty vial"), need(263,1,"Clean kwuarm"), need(223,1,"Red spiders' eggs"), need(6771,1,"Pot of weeds"), need(590,1,"Tinderbox"), need(4605,1,"Snake charm")));
        data.put(RECIPE_FOR_DISASTER__ANOTHER_COOKS_QUEST,List.of(need(221,1,"Eye of newt"), need(1909,1,"Greenman's ale"), need(2518,1,"Rotten tomato"), need(592,1,"Ashes"), need(2084,1,"Fruit blast")));
        data.put(RECIPE_FOR_DISASTER__EVIL_DAVE,List.of(need(7585,1,"A non-overgrown cat for catching rats")));
        data.put(RECIPE_FOR_DISASTER__MOUNTAIN_DWARF,List.of(need(1927,1,"Bucket of milk"), need(1933,1,"Pot of flour"), need(1944,1,"Egg"), need(1921,1,"Bowl of water"), need(1905,4,"Asgarnian ale")));
        data.put(RECIPE_FOR_DISASTER__SKRACH_UGLOGWEE,List.of(need(2876,1,"Raw chompy"), need(7225,1,"Iron spit"), need(590,1,"Tinderbox"), need(2871,1,"Ogre bellows"), need(1759,1,"Balls of wool")));
        data.put(RECIPE_FOR_DISASTER__WARTFACE__BENTNOZE,List.of(need(2309,1,"Bread"), need(2108,1,"Orange"), need(946,1,"Knife"), need(313,1,"Fishing bait"), need(1929,1,"Bucket of water"), need(973,1,"Charcoal")));
        data.put(ROMEO__JULIET,List.of(need(753,1,"Cadava berries")));
        data.put(SCRAMBLED,List.of(need(1921,1,"Bowl of water"), need(960,2,"Plank"), need(1539,6,"Nail"), need(8794,1,"Saw"), need(2347,1,"Hammer")));
        data.put(Quest.SEA_SLUG,List.of(need(1941,1,"Swamp paste")));
        data.put(SHADOWS_OF_CUSTODIA,List.of(need(307,1,"Fishing rod"), need(1517,4,"Maple logs"), need(2347,1,"Hammer"), need(847,4,"Willow longbow")));
        data.put(SHADOW_OF_THE_STORM,List.of(need(2355,1,"Silver bar")));
        data.put(SHEEP_SHEARER,List.of(need(1759,20,"Ball of wool")));
        data.put(SHILO_VILLAGE,List.of(need(952,1,"Spade"), need(954,1,"Rope"), need(1794,1,"Bronze wire"), need(1755,1,"Chisel")));
        data.put(SKIPPY_AND_THE_MOGRES,List.of(need(1929,1,"Bucket of water"), need(4239,1,"Nettle tea"), need(1927,1,"Bucket of milk"), need(1975,1,"Chocolate dust"), need(231,1,"Snape grass")));
        data.put(SLEEPING_GIANTS,List.of(need(1521,3,"Oak Logs"), need(1737,1,"Wool"), need(4819,10,"Nails"), need(2347,1,"Hammer"), need(1755,1,"Chisel")));
        data.put(TALE_OF_THE_RIGHTEOUS,List.of(need(25063,1,"A pickaxe"), need(954,1,"Rope")));
        data.put(TEARS_OF_GUTHIX,List.of(need(954,1,"Rope"), need(4702,1,"Sapphire lantern"), need(590,1,"Tinderbox"), need(1755,1,"Chisel")));
        data.put(TEMPLE_OF_IKOV,List.of(need(946,1,"Knife to get the boots of lightness"), need(9805,1,"A light source to get the boots of lightness")));
        data.put(TEMPLE_OF_THE_EYE,List.of(need(1929,1,"Bucket of water"), need(1755,1,"Chisel"), need(25063,1,"Pickaxe")));
        data.put(THE_DIG_SITE,List.of(need(233,1,"Pestle and mortar"), need(229,1,"Vial"), need(590,1,"Tinderbox"), need(1978,1,"Cup of tea"), need(954,2,"Rope"), need(1609,1,"Opal"), need(973,1,"Charcoal")));
        data.put(THE_GIANT_DWARF,List.of(need(1511,1,"Logs"), need(590,1,"Tinderbox"), need(453,1,"Coal"), need(2351,1,"Iron bar"), need(563,1,"Law rune"), need(556,1,"Air rune"), need(1607,3,"Cut sapphires"), need(2325,1,"Redberry pie")));
        data.put(THE_GOLEM,List.of(need(1761,4,"Soft clay"), need(229,1,"Vial"), need(233,1,"Pestle and mortar"), need(970,1,"Papyrus")));
        data.put(THE_HAND_IN_THE_SAND,List.of(need(229,2,"Vial"), need(1951,1,"Redberries"), need(239,1,"White berries"), need(4542,1,"Lantern lens"), need(557,5,"Earth runes"), need(1783,1,"Bucket of sand")));
        data.put(THE_HEART_OF_DARKNESS,List.of(need(11936,10,"Food")));
        data.put(THE_KNIGHTS_SWORD,List.of(need(2325,1,"Redberry pie"), need(2351,2,"Iron bar")));
        data.put(THE_LOST_TRIBE,List.of(need(9805,1,"A light source")));
        data.put(THE_QUEEN_OF_THIEVES,List.of(need(2003,1,"Stew")));
        data.put(THE_TOURIST_TRAP,List.of(need(1833,1,"Desert shirt"), need(1835,1,"Desert robe"), need(1837,1,"Desert boots"), need(2349,3,"Bronze bars"), need(2347,1,"Hammer"), need(314,50,"Feather")));
        data.put(TOWER_OF_LIFE,List.of(need(1917,1,"Beer"), need(2347,1,"Hammer"), need(8794,1,"Saw")));
        data.put(TROUBLED_TORTUGANS,List.of(need(2347,1,"Hammer"), need(8794,1,"Saw")));
        data.put(VALE_TOTEMS,List.of(need(946,1,"Knife"), need(1521,1,"Oak log")));
        data.put(WATCHTOWER,List.of(need(2357,1,"Gold bar"), need(560,1,"Death rune"), need(536,1,"Dragon bones"), need(954,2,"Rope"), need(9805,1,"A light source"), need(233,1,"Pestle and mortar"), need(530,1,"Bat bones"), need(247,1,"Jangerberries")));
        data.put(WITCHS_POTION,List.of(need(1957,1,"Onion"), need(2146,1,"Burnt meat"), need(221,1,"Eye of newt")));
        data.put(X_MARKS_THE_SPOT,List.of(need(952,1,"Spade")));
        return Map.copyOf(data);
    }
    static List<Need> exact(PvpTask task){return task==null||task.quest==null?List.of():NEEDS.getOrDefault(task.quest,List.of());}
    static boolean hasBankNeed(PvpTask task,PvpSprintSupplies s){
        for(Need n:exact(task))if(s.quantity(n.id)<n.quantity&&s.banked(n.id)>0)return true;
        return false;
    }
    static long missingPricedCost(PvpTask task,PvpSprintSupplies s){
        long cost=0;
        for(Need n:exact(task)){
            long p=s.price(n.id);
            int missing=Math.max(0,n.quantity-s.total(n.id));
            if(p>0&&missing>0)cost=Math.min(Long.MAX_VALUE/2,cost+missing*p);
        }
        return cost;
    }

    static String checklist(PvpTask task){
        if(task==null||task.quest==null)return "";
        if(!task.questItems.isEmpty())return task.questItems+"\nVerify alternatives and whether the items are tradeable. Never bury quest bones.";
        switch(task.id){
            case "impcatcher":return "1 each: black bead, red bead, white bead, yellow bead.";
            case "witch":return "Burnt meat, onion, eye of newt. Rat tail obtained during quest.";
            case "xmarks":return "Spade.";
            case "knights":return "Redberry pie, 2 iron bars, pickaxe.";
            case "cook":return "Bucket of milk, egg, pot of flour.";
            case "sheep":return "20 balls of wool.";
            case "doric":return "6 clay, 4 copper ore, 2 iron ore.";
            case "goblin":return "3 goblin mails, blue dye, orange dye.";
            case "client":return "Feather.";
            case "dorgeshuun":return "2 complete H.A.M. outfits, light source, pickaxe, food.";
            case "childrensun":return "No required supplies.";
            case "lostcity":return "Runes for Tree Spirit, knife and axe obtained under Entrana restrictions.";
            case "horror":return "Hammer, 60 steel nails, 2 planks, molten glass, swamp tar, tinderbox, elemental spell runes, arrow, sword/longsword, food.";
            default:return "Check the linked Quest Helper item requirements before buying.";
        }
    }
}
