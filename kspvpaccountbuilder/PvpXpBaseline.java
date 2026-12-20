package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

/** Exact per-profile XP comparison; the preventive guard never depends on acknowledgement. */
final class PvpXpBaseline
{
    static final String KEY = "protectedXpV1";
    static final List<Skill> PROTECTED = List.of(Skill.ATTACK, Skill.DEFENCE, Skill.PRAYER);
    private PvpXpBaseline(){}

    static boolean valid(Map<Skill,Integer> xp){
        if(xp==null)return false;
        for(Skill skill:PROTECTED){
            Integer value=xp.get(skill);
            if(value==null||value<0||value>Experience.MAX_SKILL_XP)return false;
        }
        return true;
    }

    static Map<Skill,Integer> parse(String value){
        if(value==null)return Map.of();
        String[] parts=value.split(",",-1);
        if(parts.length!=PROTECTED.size())return Map.of();
        Map<Skill,Integer> result=new EnumMap<>(Skill.class);
        try {
            for(int i=0;i<parts.length;i++)result.put(PROTECTED.get(i),Integer.parseInt(parts[i]));
        } catch(NumberFormatException e){return Map.of();}
        return valid(result)?Map.copyOf(result):Map.of();
    }

    static String encode(Map<Skill,Integer> xp){
        if(!valid(xp))throw new IllegalArgumentException("Invalid protected XP");
        return xp.get(Skill.ATTACK)+","+xp.get(Skill.DEFENCE)+","+xp.get(Skill.PRAYER);
    }

    static boolean matchesOrIncreased(Map<Skill,Integer> baseline,Map<Skill,Integer> actual){
        if(!valid(baseline)||!valid(actual))return false;
        for(Skill skill:PROTECTED)if(actual.get(skill)<baseline.get(skill))return false;
        return true;
    }

    static String changes(Map<Skill,Integer> baseline,Map<Skill,Integer> actual){
        if(!matchesOrIncreased(baseline,actual))return "Baseline unavailable or does not match this account.";
        StringBuilder text=new StringBuilder();
        for(Skill skill:PROTECTED){
            int difference=actual.get(skill)-baseline.get(skill);
            if(difference>0){
                if(text.length()>0)text.append(" · ");
                text.append(skill.getName()).append(" +").append(difference).append(" XP");
            }
        }
        return text.toString();
    }

    static final class Acknowledgement {
        final String profile;
        final Map<Skill,Integer> prior,actual;
        private Acknowledgement(String profile,Map<Skill,Integer> prior,Map<Skill,Integer> actual){
            this.profile=profile;this.prior=Map.copyOf(prior);this.actual=Map.copyOf(actual);
        }
        String description(){
            StringBuilder result=new StringBuilder();
            for(Skill skill:PROTECTED)if(!prior.get(skill).equals(actual.get(skill)))
                result.append(skill.getName()).append(": ").append(prior.get(skill)).append(" → ")
                    .append(actual.get(skill)).append(" XP (+").append(actual.get(skill)-prior.get(skill)).append(")\n");
            return result.toString();
        }
        boolean matches(String currentProfile,Map<Skill,Integer> currentBaseline,Map<Skill,Integer> currentXp){
            return profile.equals(currentProfile)&&prior.equals(currentBaseline)&&actual.equals(currentXp);
        }
    }

    static Acknowledgement acknowledgement(String profile,Map<Skill,Integer> baseline,Map<Skill,Integer> actual){
        if(profile==null||profile.isBlank()||!matchesOrIncreased(baseline,actual)||baseline.equals(actual))return null;
        return new Acknowledgement(profile,baseline,actual);
    }
}
