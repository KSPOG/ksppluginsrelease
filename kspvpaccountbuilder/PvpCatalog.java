package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.List;
import java.util.Map;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import static net.runelite.api.Quest.*;
import static net.runelite.api.Skill.*;
import static net.runelite.client.plugins.microbot.kspvpaccountbuilder.PvpTask.Category.*;

/** Conservative allowlist: no intentional Attack, Defence or Prayer XP. */
final class PvpCatalog
{
    private PvpCatalog() {}

    static final List<PvpTask> TASKS = assemble();
    private static List<PvpTask> assemble()
    {
        java.util.List<PvpTask> tasks=new java.util.ArrayList<>(baseTasks());
        tasks.addAll(PvpQuestExpansion.tasks());
        return List.copyOf(tasks);
    }

    private static List<PvpTask> baseTasks()
    {
        return List.of(
        quest("impcatcher", "Imp Catcher", false, IMP_CATCHER, List.of(), Map.of(), Map.of(MAGIC,875), false,
            "Buy or obtain the four coloured beads. Give them to Wizard Mizgog. If killing imps, use only a permitted style; never bury bones.",
            "875 Magic XP; amulet of accuracy; 1 QP", "Imp_Catcher",
            wp("Wizards' Tower: Wizard Mizgog",3103,3163,2,2), wp("Grand Exchange: buy beads",3165,3487,0,4)),
        quest("witch", "Witch's Potion", false, WITCHS_POTION, List.of(), Map.of(), Map.of(MAGIC,325), true,
            "Speak to Hetty first. Obtain a rat tail from a small rat using Magic, Ranged or Strength-only style; bring burnt meat, onion and eye of newt. Drink from the cauldron.",
            "325 Magic XP; 1 QP", "Witch%27s_Potion", wp("Hetty, Rimmington",2968,3205,0,2)),
        quest("xmarks", "X Marks the Spot", false, X_MARKS_THE_SPOT, List.of(), Map.of(), Map.of(), false,
            "Speak to Veos, follow the clues with a spade, then meet him at Port Sarim. Use the 300 XP lamp on Magic, Ranged, Strength or a noncombat skill ONLY.",
            "300 selectable XP; 1 QP; beginner clue scroll", "X_Marks_the_Spot",
            wp("Veos, Sheared Ram",3228,3242,0,2),wp("Veos, Port Sarim",3054,3245,0,2)),
        quest("knights", "The Knight's Sword", false, THE_KNIGHTS_SWORD, List.of(), Map.of(MINING,10), Map.of(SMITHING,12725), false,
            "Bring a redberry pie, two iron bars and a pickaxe. Obtain the portrait and blurite ore. Ice warriors and giants are dangerous for a pure; do not fight them. Bring food and retreat if attacked.",
            "12,725 Smithing XP; 1 QP", "The_Knight%27s_Sword",
            wp("Squire, Falador Castle",2978,3341,0,2),wp("Reldo, Varrock Castle library",3211,3494,0,2),wp("Thurgo, South Port Sarim",3000,3145,0,3)),
        quest("rune", "Rune Mysteries", false, RUNE_MYSTERIES, List.of(), Map.of(), Map.of(), false,
            "Speak to Duke Horacio in Lumbridge Castle; take the talisman to Sedridor, then visit Aubury in Varrock and return. No combat required.",
            "Rune essence mine access; 1 QP", "Rune_Mysteries",
            wp("Lumbridge Castle: Duke Horacio",3205,3208,0,3),wp("Wizards' Tower entrance",3109,3163,0,3),wp("Aubury's rune shop",3253,3401,0,3)),
        quest("cook", "Cook's Assistant", false, COOKS_ASSISTANT, List.of(), Map.of(), Map.of(COOKING,300), false,
            "Bring a bucket of milk, egg and pot of flour to the Lumbridge Castle cook. No combat required.",
            "300 Cooking XP; 1 QP", "Cook%27s_Assistant", wp("Lumbridge Castle kitchen",3209,3216,0,3)),
        quest("sheep", "Sheep Shearer", false, SHEEP_SHEARER, List.of(), Map.of(), Map.of(CRAFTING,150), false,
            "Bring 20 balls of wool to Fred, or shear sheep and spin their wool. Do not attack sheep.",
            "150 Crafting XP; 1 QP; coins", "Sheep_Shearer", wp("Fred the Farmer",3190,3273,0,3)),
        quest("doric", "Doric's Quest", false, DORICS_QUEST, List.of(), Map.of(), Map.of(MINING,1300), false,
            "Bring six clay, four copper ore and two iron ore. Buy the ore if eligible; mining iron yourself requires 15 Mining.",
            "1,300 Mining XP; 1 QP; coins", "Doric%27s_Quest",wp("Doric, north of Falador",2951,3451,0,3)),
        quest("romeo", "Romeo & Juliet", false, ROMEO__JULIET, List.of(), Map.of(), Map.of(), false,
            "Speak to Romeo in Varrock Square and follow the dialogue and cadava potion steps. No combat required.",
            "5 QP; no XP", "Romeo_%26_Juliet",wp("Romeo, Varrock Square",3211,3422,0,3)),
        quest("ernest", "Ernest the Chicken", false, ERNEST_THE_CHICKEN, List.of(), Map.of(), Map.of(), false,
            "Speak to Veronica and help Professor Oddenstein repair the machine. Beware hostile skeletons and avoid retaliation.",
            "4 QP; coins; no XP", "Ernest_the_Chicken",wp("Veronica, Draynor Manor",3109,3329,0,3)),
        quest("pirate", "Pirate's Treasure", false, PIRATES_TREASURE, List.of(), Map.of(), Map.of(), false,
            "Speak to Redbeard Frank. Bring coins for the boat and rum; follow the crate and treasure steps. Avoid fighting if possible.",
            "2 QP; treasure; no fixed XP", "Pirate%27s_Treasure",wp("Redbeard Frank, Port Sarim",3053,3251,0,3)),
        quest("misthalin", "Misthalin Mystery", false, MISTHALIN_MYSTERY, List.of(), Map.of(), Map.of(CRAFTING,600), false,
            "Speak to Abigale, take the boat and solve the manor puzzles. Follow Quest Helper and carry food.",
            "600 Crafting XP; 1 QP; gems", "Misthalin_Mystery",wp("Abigale, Lumbridge Swamp",3237,3155,0,3)),
        quest("goblin", "Goblin Diplomacy", false, GOBLIN_DIPLOMACY, List.of(), Map.of(), Map.of(CRAFTING,200), false,
            "Bring three goblin mails and blue/orange dyes, or obtain the mails from crates. Do not fight the goblins. Speak to the generals.",
            "200 Crafting XP; gold bar; 5 QP", "Goblin_Diplomacy",wp("Goblin generals, Goblin Village",2958,3512,0,3)),
        quest("losttribe", "The Lost Tribe", true, THE_LOST_TRIBE, List.of(GOBLIN_DIPLOMACY,RUNE_MYSTERIES),
            Map.of(AGILITY,13,THIEVING,13,MINING,17),Map.of(MINING,3000),false,
            "Speak to Sigmund in Lumbridge Castle. Bring a pickaxe and safe light source, follow the tunnel route and goblin diplomacy steps. No enemies need to be defeated.",
            "3,000 Mining XP; Dorgeshuun mine and bone weapon shop access; 1 QP", "The_Lost_Tribe",
            wp("Lumbridge Castle staging point",3205,3208,0,3),wp("Castle basement entrance",3209,3216,0,2)),
        quest("dorgeshuun","Death to the Dorgeshuun",true,DEATH_TO_THE_DORGESHUUN,List.of(THE_LOST_TRIBE),
            Map.of(AGILITY,23,THIEVING,23),Map.of(RANGED,2000,THIEVING,2000),true,
            "Bring two complete H.A.M. outfits, a safe light source, pickaxe and food. Meet Mistag via the castle basement. Defeat the level 50 enemy using Magic or Strength-only melee; do not use defensive casting or controlled attacks.",
            "2,000 Ranged and 2,000 Thieving XP; Dorgeshuun crossbow special attack; 1 QP", "Death_to_the_Dorgeshuun",
            wp("Lumbridge Castle basement entrance",3209,3216,0,2)),
        quest("childrensun", "Children of the Sun", true, CHILDREN_OF_THE_SUN, List.of(), Map.of(), Map.of(), false,
            "Talk to Alina or Noah on the east side of Varrock square. Follow the delegation, guard and investigation. No combat or supplies required. This is the only quest prioritized by the membership sprint.",
            "Varlamore access; 1 QP; no fixed XP", "Children_of_the_Sun",
            wp("Alina, Varrock Square",3225,3426,0,2)),
        quest("dwarf", "Dwarf Cannon", true, DWARF_CANNON, List.of(), Map.of(), Map.of(CRAFTING,750), false,
            "Speak to Captain Lawgof. Complete the railings, rescue and cannon repair. Bring food for the route. Cannon and ammunition cost GP; check live prices before purchase.",
            "750 Crafting XP; multicannon access; 1 QP", "Dwarf_Cannon",
            wp("Captain Lawgof, Coal Trucks",2567,3460,0,3)),
        quest("client", "Client of Kourend", true, CLIENT_OF_KOUREND, List.of(X_MARKS_THE_SPOT), Map.of(), Map.of(), false,
            "Bring a feather. Travel to Port Piscarilius and follow the shopkeeper investigation. Allocate both reward lamps to an allowed skill, never Attack, Defence or Prayer.",
            "Two 500 XP lamps; Kourend access benefits; 1 QP", "Client_of_Kourend",
            wp("Veos, Port Piscarilius docks",1824,3690,0,3),wp("Port Sarim departure",3054,3245,0,3)),
        quest("lostcity", "Lost City", true, LOST_CITY, List.of(), Map.of(CRAFTING,31,WOODCUTTING,36), Map.of(), true,
            "Speak to the adventurers in Lumbridge Swamp. Defeat the Tree Spirit using Magic (runes permitted) from a safe position; do not use a defence-casting style. Follow the Entrana equipment restrictions.",
            "Zanaris access; 3 QP; no fixed combat XP", "Lost_City",
            wp("Warrior, Lumbridge Swamp",3151,3207,0,3),wp("Entrana monks, Port Sarim",3048,3234,0,4)),
        quest("barcrawl", "Alfred Grimhand's Barcrawl", true, ALFRED_GRIMHANDS_BARCRAWL, List.of(), Map.of(), Map.of(), false,
            "Obtain the barcrawl card from the barbarian guard, visit the listed pubs and return. Carry coins, food, and use safe transport; drinks can damage or temporarily lower stats.",
            "Barbarian Outpost course access; Horror from the Deep prerequisite", "Alfred_Grimhand%27s_Barcrawl",
            wp("Barbarian guard, Outpost",2544,3568,0,3)),
        quest("horror", "Horror from the Deep", true, HORROR_FROM_THE_DEEP, List.of(ALFRED_GRIMHANDS_BARCRAWL), Map.of(AGILITY,35), Map.of(MAGIC,4663,STRENGTH,4663,RANGED,4663), true,
            "Dangerous bosses: prepare food, elemental spells, arrow, sword/longsword, hammer, 60 steel nails, 2 planks, molten glass, swamp tar and tinderbox. Use Magic/Ranged or Strength-only when attacking; never defensive casting or controlled melee. Do not select protected XP rewards. Consider postponing until survivable.",
            "4,662.5 XP each in Strength, Magic and Ranged; damaged god book; 2 QP", "Horror_from_the_Deep",
            wp("Larrissa, Lighthouse",2507,3634,0,3),wp("Gunnjorn, Barbarian Outpost",2547,3553,0,3)),
        training("magic", "Train Magic", false, MAGIC, 0, Map.of(), true,
            "Use non-defensive standard spellcasting on chickens/cows or noncombat spells (splash/utility where appropriate). Never use defensive autocast. Equip staff/runes; stop at target or combat ceiling.",
            "Magic and natural Hitpoints XP from damaging spells", "Manual training only", "Free-to-play_Magic_training",
            wp("Lumbridge chicken farm",3230,3296,0,5), wp("GE: purchase runes",3165,3487,0,4)),
        training("ranged", "Train Ranged", false, RANGED, 0, Map.of(), true,
            "Use Accurate or Rapid, NOT Longrange. Start on chickens then cows; upgrade bow and arrows according to Ranged level. Never bury bones.",
            "Ranged and natural Hitpoints XP", "Manual training only", "Free-to-play_Ranged_training",
            wp("Lumbridge chicken farm",3230,3296,0,5),wp("Lumbridge cow field",3256,3285,0,5)),
        training("strength", "Train Strength", false, STRENGTH, 0, Map.of(), true,
            "Use a one-Attack weapon that offers a Strength-only aggressive/crush style (e.g. iron scimitar using Slash/aggressive). Check the combat panel before every weapon change; never controlled, accurate or defensive. Start on low-level chickens.",
            "Strength and natural Hitpoints XP", "Manual training only", "Free-to-play_melee_training",
            wp("Lumbridge chicken farm",3230,3296,0,5),wp("Lumbridge cow field",3256,3285,0,5)),
        training("sandcrabs", "Members Ranged: sand crabs", true, RANGED, 0, Map.of(RANGED,20), true,
            "Bring food; use Rapid/Accurate Ranged. Avoid automatic style changes or retaliation with an unverified style. Do not attack other players.",
            "Ranged and natural Hitpoints XP", "Manual training only", "Sand_Crab", wp("Hosidius beach",1720,3465,0,5)),
        training("sandstrength","Members Strength: sand crabs",true,STRENGTH,0,Map.of(STRENGTH,20),true,
            "Bring food and a 1-Attack weapon with an aggressive Strength-only attack style. Confirm the style after weapon changes. Do not use controlled or defensive styles.",
            "Strength and natural Hitpoints XP","Manual training only","Sand_Crab",wp("Hosidius beach",1720,3465,0,5)),
        sprintTraining("gemrange", "Gemstone Crab: Ranged", RANGED,
            "Equip affordable darts, or a bow with compatible ammunition. Choose Rapid or Accurate; never Longrange. Stand at a live Gemstone Crab; use the cave when it burrows. Use the guarded trainer only after checking equipment and style."),
        sprintTraining("gemstrength", "Gemstone Crab: Strength", STRENGTH,
            "Equip an eligible 1-Attack weapon, verify Aggressive / Strength-only, and bring food. Use the cave when the crab burrows. Improve gear if you can afford it; do not train Attack to use a weapon."),
        training("sprintstarter","Starter Strength + collect drops",false,STRENGTH,10,Map.of(),true,
            "Use the tutorial weapon on chickens with Strength-only experience; collect feathers and raw chicken. Cook food or sell drops to buy affordable arrows/darts. Do not bury bones or use defensive/controlled styles.",
            "Strength, incidental HP and saleable drops","Manual startup training","Chicken",wp("Lumbridge chicken farm",3230,3296,0,4)),
        training("mine10","Mining 10 for The Knight's Sword",false,MINING,10,Map.of(),false,
            "Mine copper/tin with a bronze pickaxe. Bank or drop ore. Upgrade only if its Mining requirement is met; keep pickaxes in your inventory rather than equipping them.",
            "Mining XP; unlocks Knight's Sword requirement","KSP Mining (manual configuration; no combat)","Free-to-play_Mining_training",
            wp("Varrock east mine",3284,3363,0,4)),
        training("mine17","Mining 17 for The Lost Tribe",true,MINING,17,Map.of(),false,
            "Mine copper/tin, optionally iron at level 15. Use the best usable pickaxe from inventory; do not train Attack to equip it.",
            "Mining XP","KSP Mining (no combat)","Pay-to-play_Mining_training",wp("Varrock east mine",3284,3363,0,4)),
        training("agi13","Agility 13 for The Lost Tribe",true,AGILITY,13,Map.of(),false,
            "Train at Gnome Stronghold to 10 then Draynor rooftop to 13. Carry food for falls.",
            "Agility XP","Manual training","Agility_training",wp("Gnome Stronghold course",2474,3436,0,4),wp("Draynor rooftop",3103,3279,0,2)),
        training("thief13","Thieving 13 for The Lost Tribe",true,THIEVING,13,Map.of(),false,
            "Pickpocket men/women in Lumbridge until 5 and then cake stalls in Ardougne. Do not retaliate against guards.",
            "Thieving XP","Manual training","Thieving_training",wp("Lumbridge",3222,3218,0,4),wp("Ardougne market",2669,3309,0,4)),
        training("agi23","Agility 23 for Death to the Dorgeshuun",true,AGILITY,23,Map.of(),false,
            "Gnome Stronghold 1–10, Draynor 10–20, Al Kharid rooftop 20–23. Carry food.",
            "Agility XP","Manual training","Agility_training",wp("Gnome Stronghold course",2474,3436,0,4),
            wp("Draynor rooftop",3103,3279,0,2),wp("Al Kharid rooftop",3273,3195,0,2)),
        training("thief23","Thieving 23 for Death to the Dorgeshuun",true,THIEVING,23,Map.of(),false,
            "Pickpocket men/women to 5 then steal from cake stalls. Avoid combat and bring food.",
            "Thieving XP","Manual training","Thieving_training",wp("Lumbridge",3222,3218,0,4),wp("Ardougne market",2669,3309,0,4)),
        training("craft31","Crafting 31 for Lost City",true,CRAFTING,31,Map.of(),false,
            "Start with leather gloves (needle, thread, leather), progress through leather items or other affordable training. Verify materials and prices before purchasing.",
            "Crafting XP","Manual training or noncombat crafting plugin","Pay-to-play_Crafting_training",
            wp("Grand Exchange supplies",3165,3487,0,4)),
        training("wood36","Woodcutting 36 for Lost City",true,WOODCUTTING,36,Map.of(),false,
            "Chop regular trees to 15, oaks to 30 and willows to 36. Keep an axe in inventory; no need to raise Attack to wield it.",
            "Woodcutting XP","KSP Willow Chopper at 30+ (check configuration)","Pay-to-play_Woodcutting_training",
            wp("Varrock oaks",3166,3415,0,4),wp("Draynor willows",3087,3228,0,4)),
        training("agility35","Agility 35 for Horror from the Deep",true,AGILITY,35,Map.of(),false,
            "Gnome Stronghold course 1-10, Draynor rooftop 10-20, Al Kharid rooftop 20-30 and Varrock rooftop 30-35. Carry food for falls. Select the waypoint matching your level.",
            "Agility XP","Manual training; no combat requirements","Agility_training",
            wp("Gnome Stronghold agility course",2474,3436,0,4),wp("Draynor rooftop start",3103,3279,0,2),
            wp("Al Kharid rooftop start",3273,3195,0,2),wp("Varrock rooftop start",3221,3414,0,2)),
        money("sprintfund","Collect startup supplies / GP",false,Map.of(),false,0,
            "Collect already-dropped cowhides or feathers; cook chicken for food if needed, then sell eligible drops at the GE. Do not bury bones. If neither gear nor GP is available, use these simple drops instead of long skilling or quest detours.",
            "No intentional protected XP","Manual collection; KSP GE Looter optional","Cowhide",
            wp("Lumbridge cow field",3256,3285,0,5),wp("Lumbridge chicken farm",3230,3296,0,4),wp("Grand Exchange",3165,3487,0,4)),
        money("sprintbank","Check banked GP / supplies",false,Map.of(),false,0,
            "Open the bank to synchronize coins and supplies. Withdraw food, compatible ammunition and equipment listed in Shop before spending GP or collecting more drops.",
            "Synchronize bank coins; no XP","Manual bank access","Bank",
            wp("Lumbridge Castle bank",3208,3220,2,2),wp("Grand Exchange bank",3165,3487,0,4)),
        money("sprintstock","Sell drops / buy required supplies",false,Map.of(),false,0,
            "Withdraw required banked coins, review and sell surplus stock if needed, then use Shop to obtain only missing supplies for the current goal. The guide rechecks your inventory and GP before continuing. Keep the travel reserve and check actual GE offers. In combat-only sprint, prioritize food and ammunition.",
            "Restock, not a money grinding target","Manual purchases only","Grand_Exchange",wp("Grand Exchange",3165,3487,0,4)),
        money("loot","Collect freely available GE drops",false,Map.of(),false,0,
            "Collect only items already on the ground; sell tradeable loot at the GE. Do not attack, bury bones, or enable combat. Respect new-account trade restrictions. Profit depends on available drops.",
            "No intentional XP", "KSP GE Looter", "Grand_Exchange",wp("Grand Exchange",3165,3487,0,4)),
        money("beer","Fill beer glasses",false,Map.of(),false,1,
            "Acquire empty beer glasses, fill them at the barrel, bank filled beer and sell when profitable. Compare sale proceeds after GE tax with glass cost before starting.",
            "No intentional combat XP","KSP Mug Filler","Beer",wp("Beer barrel (KSP Mug Filler)",3099,3280,0,0),wp("Grand Exchange",3165,3487,0,4)),
        money("flip","Grand Exchange flipping",false,Map.of(),false,1,
            "Use only spare GP; compare executable buy and sell prices, tax, volume and buy limits. Do not trade when restricted; margin and profit are not guaranteed.",
            "No XP","KSP Standalone GE Flipper","Grand_Exchange",wp("Grand Exchange",3165,3487,0,4)),
        money("alch","High Level Alchemy",false,Map.of(MAGIC,55),true,1,
            "Buy profitable alch items and nature runes; equip a fire staff. Net GP = alch value minus item price and rune costs. Cast only until target; never select defensive autocast.",
            "65 Magic XP per cast, no HP XP","KSP F2P High Alch Trader (monitor Magic target)","High_Level_Alchemy",wp("Grand Exchange",3165,3487,0,4)),
        money("mining","Mine and sell copper/tin ore",false,Map.of(),false,0,
            "Mine copper/tin with a bronze pickaxe and bank ore. Use a tool from inventory if its Attack requirement is above your frozen level. Sell when trade is available.",
            "Mining XP","KSP Mining (no combat)","Copper_ore",wp("Varrock east mine",3284,3363,0,4))
        );
    }

    private static PvpTask.Waypoint wp(String label,int x,int y,int plane,int radius)
    { return new PvpTask.Waypoint(label,x,y,plane,radius); }

    private static PvpTask quest(String id,String name,boolean members,Quest q,List<Quest> prereq,
        Map<Skill,Integer> req,Map<Skill,Integer> xp,boolean combat,String instruction,String reward,String ref,PvpTask.Waypoint... route)
    { return new PvpTask(id,name,QUEST,members,q,prereq,req,xp,null,0,combat,0,instruction,reward,"Quest Helper / manual completion",ref,route); }

    private static PvpTask training(String id,String name,boolean members,Skill skill,int goal,Map<Skill,Integer> req,
        boolean combat,String instruction,String reward,String companion,String ref,PvpTask.Waypoint... route)
    { return new PvpTask(id,name,combat?COMBAT:REQUIREMENT,members,null,List.of(),req,Map.of(),skill,goal,combat,0,instruction,reward,companion,ref,route); }

    private static PvpTask sprintTraining(String id,String name,Skill skill,String instruction)
    {
        return new PvpTask(id,name,COMBAT,true,null,List.of(CHILDREN_OF_THE_SUN),Map.of(),Map.of(),skill,0,true,0,
            instruction,skill.getName()+" and incidental Hitpoints XP","Built-in guarded Gemstone Crab trainer (optional)",
            "Gemstone_Crab/Strategies",wp("Tlati Rainforest crab cave approach",1274,3168,0,5));
    }

    private static PvpTask money(String id,String name,boolean members,Map<Skill,Integer> req,boolean combat,int cash,
        String instruction,String reward,String companion,String ref,PvpTask.Waypoint... route)
    { return new PvpTask(id,name,MONEY,members,null,List.of(),req,Map.of(),combat?MAGIC:null,0,combat,cash,instruction,reward,companion,ref,route); }

    static final List<String> EXCLUDED = List.of(
        "Waterfall Quest / Fight Arena / Vampire Slayer / Death Plateau — Attack XP.",
        "Dragon Slayer I / Nature Spirit — Defence XP.",
        "The Restless Ghost / Priest in Peril — Prayer XP; Animal Magnetism has these prerequisites.",
        "Scorpion Catcher — requires 31 Prayer. Do not raise Prayer for it.",
        "Unverified combat plugins, controlled melee, Longrange, defensive autocast, bones/ashes offering and automatic XP lamps."
    );
}
