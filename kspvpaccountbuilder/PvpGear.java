package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import static net.runelite.api.Skill.*;

/** Eligible examples, not automated equipment changes. */
final class PvpGear
{
    private PvpGear() {}

    static String forSkill(PvpProgress.Snapshot snapshot,PvpBuildConfig config,net.runelite.api.Skill skill)
    {
        if(skill!=RANGED&&skill!=STRENGTH&&skill!=MAGIC)return "";
        if(snapshot==null)return "Log in for level-based gear suggestions.";
        boolean members=snapshot.memberWorld&&config.membership()==PvpBuildConfig.Membership.MEMBERS;
        if(skill==STRENGTH) {
            int strength=snapshot.level(STRENGTH);
            String melee=strength>=40?"Iron scimitar for training; rune warhammer (40 Strength, no Attack requirement) for a knockout.":
                "Iron scimitar (1 Attack); work toward 40 Strength for a rune warhammer.";
            if(members&&strength>=60)melee+=" Obsidian maul (60 Strength, no Attack requirement).";
            return melee+" Always select the Aggressive/Strength-only style.";
        }
        if(skill==RANGED) {
            int ranged=snapshot.level(RANGED);
            String bow=ranged>=30?"Maple shortbow":ranged>=20?"Willow shortbow":ranged>=5?"Oak shortbow":"Shortbow";
            String armour=ranged>=40?"Green d'hide chaps and vambraces (not the body)":ranged>=20?"Studded chaps and coif (not the body)":"Leather gear";
            return bow+" with compatible arrows. "+armour+". Use Rapid or Accurate only."
                +(members?" Affordable darts are also an option.":"")
                +(members&&ranged>=28?" Dorgeshuun crossbow (28 Ranged) is another option; check bolt supply.":"");
        }
        return "Elemental staff, wizard robes/hat, amulet of magic, appropriate runes. Never use defensive autocast.";
    }

    static String suggestions(PvpProgress.Snapshot snapshot,PvpBuildConfig config)
    {
        if(snapshot==null)return "Log in for level-based gear suggestions.";
        String sprint=PvpSprintPolicy.active(config)?"\n\nMembership sprint\n"+PvpSprintPolicy.advice(snapshot)
            +" Darts offer fast attacks; use only affordable ammunition you can equip. Keep Strength training with a 1-Attack weapon.": "";
        return "Strength\n"+forSkill(snapshot,config,STRENGTH)+"\n\nRanged\n"+forSkill(snapshot,config,RANGED)
            +"\n\nMagic\n"+forSkill(snapshot,config,MAGIC)
            +"\n\nBefore changing weapons, disable auto-retaliate and recheck the combat style. Buy only within your budget."+sprint;
    }
}
