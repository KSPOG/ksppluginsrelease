package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import static net.runelite.api.Skill.*;

/** Eligible examples, not automated equipment changes. */
final class PvpGear
{
    private PvpGear() {}

    static String suggestions(PvpProgress.Snapshot snapshot,PvpBuildConfig config)
    {
        if(snapshot==null)return "Log in for level-based gear suggestions.";
        int ranged=snapshot.level(RANGED),strength=snapshot.level(STRENGTH);
        boolean members=snapshot.memberWorld&&config.membership()==PvpBuildConfig.Membership.MEMBERS;
        String bow=ranged>=30?"Maple shortbow":ranged>=20?"Willow shortbow":ranged>=5?"Oak shortbow":"Shortbow";
        String armour=ranged>=40?"Green d'hide chaps and vambraces (not the body)":ranged>=20?"Studded chaps and coif (not the body)":"Leather gear";
        String melee=strength>=40?"Iron scimitar for training; rune warhammer (40 Strength, no Attack requirement) for a knockout.":
            "Iron scimitar (1 Attack); work toward 40 Strength for a rune warhammer.";
        if(members&&strength>=60)melee+=" Obsidian maul (60 Strength, no Attack requirement).";
        String sprint=PvpSprintPolicy.active(config)?"\n\nMembership sprint\n"+PvpSprintPolicy.advice(snapshot)
            +" Darts offer fast attacks; use only affordable ammunition you can equip. Keep Strength training with a 1-Attack weapon.": "";
        return "Strength\n"+melee+" Always select the Aggressive/Strength-only style.\n\n"
            +"Ranged\n"+bow+" with compatible arrows. "+armour+". Use Rapid or Accurate only."
            +(members&&ranged>=28?" Dorgeshuun crossbow (28 Ranged) is another option; check bolt supply.":"")
            +"\n\nMagic\nElemental staff, wizard robes/hat, amulet of magic, appropriate runes. Never use defensive autocast."
            +"\n\nBefore changing weapons, disable auto-retaliate and recheck the combat style. Buy only within your budget."+sprint;
    }
}
