package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import static net.runelite.api.Quest.*;

/** Review catalog for quests not admitted to the pure allowlist. Never used by automation. */
final class PvpQuestReview {
    private static final Map<Quest,String> EXCLUSIONS=exclusions();
    private static Map<Quest,String> exclusions(){
        Map<Quest,String> reasons=new EnumMap<>(Quest.class);
        reasons.put(ANIMAL_MAGNETISM, "Incompatible prerequisite: The Restless Ghost");
        reasons.put(ANOTHER_SLICE_OF_HAM, "Protected skill requirement: Prayer 25");
        reasons.put(A_NIGHT_AT_THE_THEATRE, "Incompatible prerequisite: A Taste Of Hope");
        reasons.put(A_SOULS_BANE, "Fixed reward: 500 Hitpoints Experience");
        reasons.put(A_TASTE_OF_HOPE, "Protected skill requirement: Attack 40");
        reasons.put(BARBARIAN_TRAINING, "Incompatible prerequisite: Tai Bwo Wannai Trio");
        reasons.put(BETWEEN_A_ROCK, "Protected skill requirement: Defence 30");
        reasons.put(CABIN_FEVER, "Incompatible prerequisite: Rum Deal");
        reasons.put(COLD_WAR, "Fixed reward: 40 Attack Experience");
        reasons.put(CREATURE_OF_FENKENSTRAIN, "Incompatible prerequisite: Priest In Peril");
        reasons.put(CURSE_OF_THE_EMPTY_LORD, "Incompatible prerequisite: Desert Treasure I");
        reasons.put(DARKNESS_OF_HALLOWVALE, "Incompatible prerequisite: In Aid Of The Myreque");
        reasons.put(DEATH_PLATEAU, "Fixed reward: 3,000 Attack Experience");
        reasons.put(DEFENDER_OF_VARROCK, "Incompatible prerequisite: Garden Of Tranquillity");
        reasons.put(DESERT_TREASURE_I, "Incompatible prerequisite: Priest In Peril");
        reasons.put(DESERT_TREASURE_II__THE_FALLEN_EMPIRE, "Incompatible prerequisite: Desert Treasure I");
        reasons.put(DEVIOUS_MINDS, "Incompatible prerequisite: Wanted");
        reasons.put(DRAGON_SLAYER_I, "Fixed reward: 18,650 Defence Experience");
        reasons.put(DRAGON_SLAYER_II, "Incompatible prerequisite: Legends Quest");
        reasons.put(DREAM_MENTOR, "Fixed reward: 15,000 Hitpoints Experience");
        reasons.put(EADGARS_RUSE, "Incompatible prerequisite: Troll Stronghold");
        reasons.put(ENAKHRAS_LAMENT, "Protected skill requirement: Prayer 43");
        reasons.put(ENTER_THE_ABYSS, "Requires Wilderness entry; no safe automatic route.");
        reasons.put(FAIRYTALE_II__CURE_A_QUEEN, "Incompatible prerequisite: Fairytale I  Growing Pains");
        reasons.put(FAIRYTALE_I__GROWING_PAINS, "Fixed reward: 2,000 Attack Experience");
        reasons.put(FAMILY_CREST, "Requires Wilderness combat; no safe automatic route.");
        reasons.put(FIGHT_ARENA, "Fixed reward: 12,175 Attack Experience");
        reasons.put(GARDEN_OF_TRANQUILLITY, "Incompatible prerequisite: Creature Of Fenkenstrain");
        reasons.put(GHOSTS_AHOY, "Fixed reward: 2,400 Prayer Experience");
        reasons.put(GRIM_TALES, "Fixed reward: 5,000 Hitpoints Experience");
        reasons.put(HAUNTED_MINE, "Incompatible prerequisite: Priest In Peril");
        reasons.put(HIS_FAITHFUL_SERVANTS, "Fixed reward: 20,000 Prayer Experience");
        reasons.put(HOLY_GRAIL, "Protected skill requirement: Attack 20");
        reasons.put(HOPESPEARS_WILL, "Protected skill requirement: Prayer 50");
        reasons.put(IN_AID_OF_THE_MYREQUE, "Fixed reward: 2,000 Defence Experience");
        reasons.put(IN_SEARCH_OF_THE_MYREQUE, "Fixed reward: 600 Hitpoints Experience");
        reasons.put(KINGS_RANSOM, "Protected skill requirement: Defence 65");
        reasons.put(LAIR_OF_TARN_RAZORLOR, "Incompatible prerequisite: Haunted Mine");
        reasons.put(LAND_OF_THE_GOBLINS, "Incompatible prerequisite: Another Slice Of Ham");
        reasons.put(LEGENDS_QUEST, "Protected skill requirement: Prayer 42");
        reasons.put(LUNAR_DIPLOMACY, "Protected skill requirement: Defence 40");
        reasons.put(MAGE_ARENA_I, "Wilderness PvP exposure; not a safe automated task.");
        reasons.put(MAGE_ARENA_II, "Wilderness PvP exposure; not a safe automated task.");
        reasons.put(MAKING_FRIENDS_WITH_MY_ARM, "Incompatible prerequisite: Swan Song");
        reasons.put(MAKING_HISTORY, "Fixed reward: 1,000 Prayer Experience");
        reasons.put(MONKEY_MADNESS_I, "Incompatible prerequisite: The Grand Tree");
        reasons.put(MONKEY_MADNESS_II, "Incompatible prerequisite: The Eyes Of Glouphrie");
        reasons.put(MOUNTAIN_DAUGHTER, "Fixed reward: 2,000 Prayer Experience");
        reasons.put(MOURNINGS_END_PART_I, "Fixed reward: 25,000 Hitpoints Experience");
        reasons.put(MOURNINGS_END_PART_II, "Incompatible prerequisite: Mournings End Part I");
        reasons.put(MY_ARMS_BIG_ADVENTURE, "Incompatible prerequisite: Eadgars Ruse");
        reasons.put(NATURE_SPIRIT, "Fixed reward: 2,000 Hitpoints Experience");
        reasons.put(OBSERVATORY_QUEST, "Random constellation reward can grant protected combat XP or Hitpoints.");
        reasons.put(OLAFS_QUEST, "Fixed reward: 12,000 Defence Experience");
        reasons.put(PRIEST_IN_PERIL, "Fixed reward: 1,406 Prayer Experience");
        reasons.put(RAG_AND_BONE_MAN_I, "Fixed reward: 500 Prayer Experience");
        reasons.put(RAG_AND_BONE_MAN_II, "Protected skill requirement: Defence 20");
        reasons.put(RECIPE_FOR_DISASTER, "Full quest requires incompatible prerequisites; use eligible subquests listed separately.");
        reasons.put(RECIPE_FOR_DISASTER__CULINAROMANCER, "Incompatible prerequisite: Desert Treasure I");
        reasons.put(RECIPE_FOR_DISASTER__KING_AWOWOGEI, "Incompatible prerequisite: Monkey Madness I");
        reasons.put(RECIPE_FOR_DISASTER__LUMBRIDGE_GUIDE, "Incompatible prerequisite: Nature Spirit");
        reasons.put(RECRUITMENT_DRIVE, "Fixed reward: 1,000 Prayer Experience");
        reasons.put(REGICIDE, "Incompatible prerequisite: Underground Pass");
        reasons.put(ROVING_ELVES, "Incompatible prerequisite: Regicide");
        reasons.put(RUM_DEAL, "Protected skill requirement: Prayer 47");
        reasons.put(SCORPION_CATCHER, "Requires 31 Prayer.");
        reasons.put(SECRETS_OF_THE_NORTH, "Incompatible prerequisite: Making Friends With My Arm");
        reasons.put(SHADES_OF_MORTTON, "Incompatible prerequisite: Priest In Peril");
        reasons.put(SINS_OF_THE_FATHER, "Protected skill requirement: Attack 50");
        reasons.put(SONG_OF_THE_ELVES, "Incompatible prerequisite: Mournings End Part Ii");
        reasons.put(SPIRITS_OF_THE_ELID, "Fixed reward: 8,000 Prayer Experience");
        reasons.put(SWAN_SONG, "Fixed reward: 10,000 Prayer Experience");
        reasons.put(TAI_BWO_WANNAI_TRIO, "Fixed reward: 2,500 Attack Experience");
        reasons.put(THE_BLOOD_MOON_RISES, "Incompatible prerequisite: A Night At The Theatre");
        reasons.put(THE_CURSE_OF_ARRAV, "Incompatible prerequisite: Defender Of Varrock");
        reasons.put(THE_EYES_OF_GLOUPHRIE, "Incompatible prerequisite: The Grand Tree");
        reasons.put(THE_FREMENNIK_EXILES, "Incompatible prerequisite: Lunar Diplomacy");
        reasons.put(THE_FREMENNIK_TRIALS, "Fixed reward: 2,812 Hitpoints Experience");
        reasons.put(THE_GENERALS_SHADOW, "Incompatible prerequisite: Curse Of The Empty Lord");
        reasons.put(THE_GRAND_TREE, "Fixed reward: 18,400 Attack Experience");
        reasons.put(THE_PATH_OF_GLOUPHRIE, "Incompatible prerequisite: The Eyes Of Glouphrie");
        reasons.put(THE_RESTLESS_GHOST, "Fixed reward: 1,125 Prayer Experience");
        reasons.put(THE_SLUG_MENACE, "Incompatible prerequisite: Wanted");
        reasons.put(TREE_GNOME_VILLAGE, "Fixed reward: 11,450 Attack Experience");
        reasons.put(TROLL_ROMANCE, "Incompatible prerequisite: Troll Stronghold");
        reasons.put(TROLL_STRONGHOLD, "Incompatible prerequisite: Death Plateau");
        reasons.put(UNDERGROUND_PASS, "Fixed reward: 3,000 Attack Experience");
        reasons.put(VAMPYRE_SLAYER, "Fixed reward: 4,825 Attack Experience");
        reasons.put(WANTED, "Incompatible prerequisite: Recruitment Drive");
        reasons.put(WATERFALL_QUEST, "Fixed reward: 13,750 Attack Experience");
        reasons.put(WHAT_LIES_BELOW, "Fixed reward: 2,000 Defence Experience");
        reasons.put(WHILE_GUTHIX_SLEEPS, "Incompatible prerequisite: Defender Of Varrock");
        reasons.put(WITCHS_HOUSE, "Fixed Hitpoints XP (only incidental combat HP is allowed).");
        return Map.copyOf(reasons);
    }
    static String describe(PvpProgress.Snapshot snapshot,PvpBuildConfig config){
        Set<Quest> listed=EnumSet.noneOf(Quest.class);
        for(PvpTask t:PvpCatalog.TASKS)if(t.quest!=null)listed.add(t.quest);
        StringBuilder text=new StringBuilder("Not recommended: protected XP, incompatible prerequisites, unverified data or unsafe travel. Unknown quests are not assumed safe.\n");
        for(Quest q:Quest.values())if(!listed.contains(q)){
            text.append("\n").append(q.getName()).append(" — ")
                .append(EXCLUSIONS.getOrDefault(q,"Manual review: reward, prerequisites or route not fully audited.")).append("\n");
        }
        return text.toString();
    }
}
