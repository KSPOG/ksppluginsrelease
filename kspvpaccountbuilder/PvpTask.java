package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;

final class PvpTask
{
    enum Category { QUEST, COMBAT, REQUIREMENT, MONEY }

    final String id, name, instructions, reward, companion, reference;
    final Category category;
    final boolean members;
    final Quest quest;
    final List<Quest> prerequisites;
    final Map<Skill, Integer> levels, fixedXp;
    final Skill trainingSkill;
    final int goalLevel;
    final List<Waypoint> waypoints;
    final boolean earnsCombatXp;
    final int minimumCash;
    final int minimumQuestPoints;
    final String manualChecks,questItems;
    final boolean autoEligible;

    PvpTask(String id, String name, Category category, boolean members, Quest quest,
            List<Quest> prerequisites, Map<Skill, Integer> levels, Map<Skill, Integer> fixedXp,
            Skill trainingSkill, int goalLevel, boolean earnsCombatXp, int minimumCash,
            String instructions, String reward, String companion, String reference, Waypoint... waypoints)
    {
        this(id,name,category,members,quest,prerequisites,levels,fixedXp,trainingSkill,goalLevel,earnsCombatXp,
            minimumCash,instructions,reward,companion,reference,0,"","",true,waypoints);
    }

    PvpTask(String id, String name, Category category, boolean members, Quest quest,
            List<Quest> prerequisites, Map<Skill, Integer> levels, Map<Skill, Integer> fixedXp,
            Skill trainingSkill, int goalLevel, boolean earnsCombatXp, int minimumCash,
            String instructions, String reward, String companion, String reference,
            int minimumQuestPoints,String manualChecks,String questItems,boolean autoEligible,Waypoint... waypoints)
    {
        this.minimumQuestPoints=minimumQuestPoints;this.manualChecks=manualChecks;this.questItems=questItems;
        this.autoEligible=autoEligible&&waypoints.length>0;
        this.id = id;
        this.name = name;
        this.category = category;
        this.members = members;
        this.quest = quest;
        this.prerequisites = List.copyOf(prerequisites);
        this.levels = immutableSkills(levels);
        this.fixedXp = immutableSkills(fixedXp);
        this.trainingSkill = trainingSkill;
        this.goalLevel = goalLevel;
        this.earnsCombatXp = earnsCombatXp;
        this.minimumCash = minimumCash;
        this.instructions = instructions;
        this.reward = reward;
        this.companion = companion;
        this.reference = reference;
        this.waypoints = List.of(waypoints);
        if (waypoints.length == 0 && category!=Category.QUEST) throw new IllegalArgumentException("Waypoint required: " + id);
    }

    private static Map<Skill, Integer> immutableSkills(Map<Skill, Integer> values)
    {
        Map<Skill, Integer> copy = new EnumMap<>(Skill.class);
        copy.putAll(values);
        return Collections.unmodifiableMap(copy);
    }

    static final class Waypoint
    {
        final String label;
        final WorldPoint point;
        final int radius;

        Waypoint(String label, int x, int y, int plane, int radius)
        {
            this.label = label;
            this.point = new WorldPoint(x, y, plane);
            this.radius = radius;
        }

        boolean reached(WorldPoint here) { return here != null && here.getPlane() == point.getPlane() && here.distanceTo(point) <= radius; }
        @Override public String toString() { return label; }
    }
}
