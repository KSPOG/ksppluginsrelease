package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.HashSet;
import java.util.Set;
import net.runelite.client.config.ConfigItem;

public final class ConfigCompatibilityTest
{
    // Saved keys in the dev build at PR 505.
    private static final String ORIGINAL =
            "skillMode objective gpWeight xpWeight reevaluateMinutes " +
            "miningTarget woodcuttingTarget fishingTarget bankWhenFull stopIfMembersWorld " +
            "avoidWilderness failureLimit progressive autoLocation worldHop " +
            "competitionSeconds respawnGraceSeconds playerCompetitionRadius wildernessThreatRadius wildernessEscapeHp " +
            "autoIncludeCombat combatTarget combatStyle combatAutoGear combatFood " +
            "combatEatAtPercent combatMinLootGp combatAreaRadius combatLootRadius combatAllowDangerousAuto " +
            "autoIncludeProcessing processingTarget geAutoTrade geAutoBuy geAutoSell " +
            "geBatchUnits geMinProcessingBatchUnits geMaxSpendGp geCoinReserve geCoinReservePercent " +
            "geMinProfitGpHour geSellIntervalMinutes geRepriceMinutes geRepricePercent geMaxReprices " +
            "miningGoal woodcuttingGoal fishingGoal cookingGoal craftingGoal " +
            "smithingGoal coinGoal showFinance showSkills showProduction " +
            "showDetails saveGeHistory allowTrainingLoss maxLossHour maxLossSession " +
            "maxRestockUnits adaptivePace marketScreen pauseOnBurn showBasis " +
            "autoScope preferGoals stockOnly reinvestPercent protectCoinGoal allowRangeBurns sessionTrends";

    public static void main(String[] args)
    {
        var descriptor = KspF2pGatheringProfitPlugin.class.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class);
        if (descriptor == null || !descriptor.version().equals(KspF2pGatheringProfitPlugin.VERSION))
            throw new AssertionError("Unexpected plugin descriptor version");
        Set<String> keys = new HashSet<>();
        for (var method : KspF2pGatheringProfitConfig.class.getDeclaredMethods())
        {
            ConfigItem item = method.getAnnotation(ConfigItem.class);
            if (item != null && !keys.add(item.keyName())) throw new AssertionError(item.keyName());
        }
        for (String key : ORIGINAL.split(" "))
            if (!keys.contains(key)) throw new AssertionError("Missing key " + key);
        for (String name : "MAX_GP MAX_XP BALANCED GP_PRIORITY XP_PRIORITY COMBINED CUSTOM CAPITAL_GROWTH".split(" "))
            KspF2pGatheringProfitConfig.Objective.valueOf(name);
        KspF2pGatheringProfitConfig config = new KspF2pGatheringProfitConfig() {};
        if (config.sessionTrends() || config.allowRangeBurns() || config.stockOnly() || config.protectCoinGoal()
                || config.reinvestPercent() != 100 || config.preferGoals() || config.allowTrainingLoss() || config.saveGeHistory() || config.adaptivePace()
                || config.marketScreen() || config.maxRestockUnits() != 0 || config.coinGoal() != 0)
            throw new AssertionError("Unexpected opt-in default");
        for (ProcessingProfitMethod method : ProcessingProfitMethod.values())
            KspF2pGatheringProfitConfig.ProcessingTarget.valueOf(method.name());
        if (!"ksp-f2p-gathering-profit".equals(KspF2pGatheringProfitConfig.GROUP))
            throw new AssertionError("Changed configuration group");
        System.out.println("Saved key, objective and opt-in compatibility checks passed.");
    }
}
