package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.ProgressBarComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import javax.inject.Inject;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.List;

/**
 * Compact, grouped status display. Avoids wrapping long GE status strings
 * into the adjacent fields (previously "GE sale queued ... batching locally"
 * occupied three or four lines in the 260px panel).
 */
public class KspF2pGatheringProfitOverlay extends OverlayPanel
{
    private static final int PANEL_WIDTH = 306;
    private static final int MAX_VALUE_LENGTH = 33;
    private final KspF2pGatheringProfitPlugin plugin;
    @Inject private KspF2pGatheringProfitConfig config;

    @Inject
    public KspF2pGatheringProfitOverlay(KspF2pGatheringProfitPlugin plugin)
    {
        super(plugin);
        this.plugin = plugin;
        setPosition(OverlayPosition.TOP_LEFT);
        setNaughty();
    }

    private void section(String heading)
    {
        panelComponent.getChildren().add(TitleComponent.builder().text(heading).build());
    }

    private void line(String label, String value)
    {
        panelComponent.getChildren().add(LineComponent.builder()
                .left(label).right(clip(value)).build());
    }

    private static String clip(String value)
    {
        if (value == null || value.isEmpty()) return "-";
        String clean = value.replace('\n', ' ').replace('\r', ' ').trim();
        return clean.length() <= MAX_VALUE_LENGTH ? clean
                : clean.substring(0, MAX_VALUE_LENGTH - 3) + "...";
    }

    private static String humanize(String text)
    {
        if (text == null || text.isEmpty() || "-".equals(text)) return "-";
        String[] parts = text.toLowerCase(Locale.ROOT).replace('_', ' ').split(" ");
        StringBuilder out = new StringBuilder();
        for (String part : parts)
        {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    private static String shortStatus(String raw)
    {
        if (raw == null) return "-";
        if (raw.startsWith("Gathering:")) return "Gathering";
        if (raw.startsWith("Walking:")) return "Travelling to resources";
        if (raw.startsWith("GE sale queued")) return "Batching locally";
        if (raw.startsWith("GE buy blocked:") && raw.contains("spending cap"))
            return "Buy blocked: raise spending cap";
        if (raw.startsWith("GE buy blocked:") && raw.contains("coins incl. reserve"))
            return "Buy blocked: insufficient coins";
        if (raw.startsWith("GE item lookup unavailable:"))
            return "GE item lookup unavailable";
        if (raw.startsWith("GE exact item lookup unavailable:"))
            return "GE item name unresolved";
        if (raw.startsWith("GE ") && raw.length() > MAX_VALUE_LENGTH)
            return clip(raw.substring(3));
        return clip(raw);
    }

    private static String elapsed(long millis)
    {
        long seconds = Math.max(0L, millis / 1000L);
        return String.format("%02d:%02d:%02d", seconds / 3600L,
                (seconds / 60L) % 60L, seconds % 60L);
    }

    private static String gp(long value)
    {
        return String.format("%,d GP", value);
    }

    private void trends(GeHistory history, GeCollectionJournal journal)
    {
        line("Buys / sales", journal.buys() + " / " + journal.sales());
        line("Partial fills", Long.toString(journal.partials()));
        line("Gross less received", gp(journal.receiptDifference()));
        line("Yesterday UTC", gp(journal.basis.day(System.currentTimeMillis() - 86400000L)));
        SessionStats stats = history.stats();
        if (history.statsFailed()) line("Session trends", "Paused, check file");
        if (stats == null) return;
        if (stats.previous != null)
        {
            line("Prior matched", gp(stats.previous.margin));
            line("Prior overall XP/h", Long.toString(stats.previous.xpHour()));
        }
        SessionStats.Sample current = stats.current;
        if (current == null) return;
        line("Overall XP/h", Long.toString(current.xpHour()));
        line("Projected GP", gp(current.projected));
        line("Sample matched", gp(current.margin));
        line("Banking", elapsed(current.banking));
        line("Travel", elapsed(current.travel));
        line("GE buying", elapsed(current.buying));
        line("GE selling", elapsed(current.selling));
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        KspF2pGatheringProfitScript script = plugin.getScript();
        if (script == null) return super.render(graphics);

        panelComponent.setPreferredSize(new Dimension(PANEL_WIDTH, 0));
        section("KSP F2P Profit  v" + KspF2pGatheringProfitPlugin.VERSION);

        line("Objective", config.objective().toString());
        line("Skill", humanize(script.getActiveSkill()));
        line("Method", humanize(script.getMethodName()));
        line("Activity", shortStatus(script.getStatus()));
        if (config.showDetails())
        {
            line("Observed activity", humanize(script.getObservedActivity()));
            line("Activity time", elapsed(script.getObservedActivityMillis()));
            line("Sampled session", elapsed(script.getObservedSessionMillis()));
        }

        line("GE", shortStatus(script.getGeStatus()));
        if (config.showFinance())
        {
            long coins = script.observedCoins();
            GeSpendingBudget limits = GeSpendingBudget.configured(coins, config);
            line("Observed coins", gp(coins));
            line("Reserved", gp(Math.min(coins, limits.reserve())));
            line("Spendable", gp(limits.spendable()));
            if (config.coinGoal() > 0)
                line("Coin goal", coins >= config.coinGoal() ? "Reached" : gp(config.coinGoal() - coins) + " left");
            if (script.getGeQueuedValue() > 0)
                line("Queued sales", gp(script.getGeQueuedValue()));
        }

        if (config.showSkills())
        {
            SkillGoals.Progress goals = script.goals();
            if (goals != null && goals.configured > 0)
            {
                line("Skill goals met", goals.complete + " / " + goals.configured);
                if (!goals.finished()) line("All goals XP left", String.format("%,d", goals.remainingXp));
            }
            List<KspF2pGatheringProfitScript.SkillProgress> skillLevels = script.getSkillProgress();
            if (!skillLevels.isEmpty())
            {
                section("SKILL PROGRESS");
                for (KspF2pGatheringProfitScript.SkillProgress progress : skillLevels)
                {
                    String skillName = humanize(progress.skill.name());
                    int baseline = script.startingXp(progress.skill);
                    int gained = baseline < 0 ? 0 : Math.max(0, progress.level - net.runelite.api.Experience.getLevelForXp(baseline));
                    line(skillName, "Level " + progress.level + " / 99" + (gained > 0 ? " (+" + gained + ")" : ""));
                    int goal = SkillGoals.target(config, progress.skill);
                    if (goal > 0)
                    {
                        int left = net.runelite.api.Experience.getXpForLevel(goal) - progress.currentXp;
                        line("Goal " + goal, left <= 0 ? "Reached" : String.format("%,d XP left", left));
                        long seconds = SkillGoals.secondsRemaining(left, progress.currentXp - baseline, script.sessionMillis());
                        if (seconds > 0) line("Est. time to goal", elapsed(seconds * 1000));
                    }

                    // RuneLite's native progress bar handles scaling in the
                    // overlay layout, rather than drawing graphics by hand.
                    ProgressBarComponent bar = new ProgressBarComponent();
                    bar.setMinimum(0);
                    bar.setMaximum(progress.levelXpSpan);
                    bar.setValue(progress.xpIntoLevel);
                    bar.setLabelDisplayMode(ProgressBarComponent.LabelDisplayMode.PERCENTAGE);
                    panelComponent.getChildren().add(bar);

                    if (progress.level < 99)
                        line("To level " + (progress.level + 1),
                                String.format("%,d XP", progress.xpToNext));
                    else
                        line("Level 99", "Maximum level");
                }
            }
        }

        if (config.showFinance())
        {
            section("PROFIT");
            GeCollectionJournal journal = script.history().journal();
            if (config.saveGeHistory() && script.history().failed())
                line("GE history", "Paused, check account/file");
            else if (config.saveGeHistory() && journal != null)
            {
                line("Recorded buys", gp(journal.purchases()));
                line("Recorded receipts", gp(journal.receipts()));
                if (config.sessionTrends()) trends(script.history(), journal);
                if (config.showBasis())
                {
                    CostBasis costs = journal.basis;
                    CostBasis.Allocation allocation = costs.allocation();
                    line("Tracked stock cost", gp(allocation.total));
                    if (config.showDetails())
                    {
                        line("Produced stock", gp(allocation.produced));
                        line("Purchased or mixed", gp(allocation.total - allocation.produced));
                    }
                    var unrealized = journal.unrealized();
                    line("Est. unrealized", unrealized.isPresent() ? gp(unrealized.getAsLong()) : "Missing quote");
                    if (costs.writeOffs() > 0) line("Failed batch costs", gp(costs.writeOffs()));
                    line("Matched session", gp(journal.sessionMargin()));
                    journal.hourlyMargin(System.currentTimeMillis()).ifPresent(value -> line("Matched GP/h", gp(value)));
                    line("Matched today UTC", gp(costs.day(System.currentTimeMillis())));
                    line("Matched lifetime", gp(costs.matched()));
                    if (costs.soldCost() > 0)
                        line("Matched ROI", String.format("%.1f%%", 100.0 * costs.matched() / costs.soldCost()));
                    if (costs.unknownSales() > 0)
                        line("Unmatched items", Long.toString(costs.unknownSales()));
                }
            }
            line(script.isProcessingMode() ? "Projected margin/h" : "Est. GP/h",
                    gp(script.getGpHour()));
            if (!script.isProcessingMode())
                line(script.isCombatMode() ? "Gross loot/h" : "Measured GP/h",
                        gp(script.getRealGpHour()));
            else
            {
                line("Est. input cost", gp(script.estimatedInputs()));
                line("Est. margin", gp(script.getProcessingMargin()));
            }

            if (script.isCombatMode())
                line("Loot value", gp(script.getCombatLootGp()));
            if (script.getGeSpent() > 0 || script.getGeReceived() > 0)
            {
                line("GE buys confirmed", gp(script.getGeSpent()));
                line("GE proceeds observed", gp(script.getGeReceived()));
            }
        }

        section("SESSION");
        if (config.showSkills())
        {
            line("XP/h", String.format("%,d", script.getActualXpHour()));
            line("XP gained", String.format("%,d", script.getXpGained()));
        }

        if (script.isCombatMode())
        {
            line("Items looted", String.format("%,d", script.getGathered()));
            line("Gear", script.getGearHint());
        }
        else if (script.isProcessingMode() && config.showProduction())
        {
            line("Items produced", String.format("%,d", script.getGathered()));
            MarketHistory.Summary market = script.currentMarket();
            if (market != null)
            {
                line("Market volume/h", String.format("%,d", market.hourlyVolume));
                if (script.buySeconds() > 0) line("Input volume time", elapsed(script.buySeconds() * 1000));
                if (script.saleSeconds() > 0) line("Sale volume time", elapsed(script.saleSeconds() * 1000));
                line("Price trend", String.format("%+.1f%%", market.trend * 100));
            }
            ProcessingProfitMethod recipe = script.currentProduction();
            if (script.estimatedBurns())
            {
                long samples = script.yieldSamples();
                line("Burn model", samples >= 20 ? "Measured (" + samples + ")" : "Threshold estimate");
            }
            if (recipe != null && recipe.recipe.station() == ProductionRecipe.Station.TANNER)
                line("Fee per hide", gp(recipe.recipe.feePerAttempt()));
            GeCollectionJournal journal = script.history().journal();
            if (config.saveGeHistory() && recipe != null && journal != null)
            {
                long attempts = journal.performance.attempts(recipe);
                if (attempts > 0)
                {
                    long successes = journal.performance.successes(recipe);
                    line("Recorded attempts", String.format("%,d", attempts));
                    line("Success rate", String.format("%.1f%%", 100.0 * successes / attempts));
                    line("Failed attempts", Long.toString(attempts - successes));
                    if (config.showBasis() && config.showFinance())
                        line("Recipe matched", gp(journal.basis.recipe(recipe)));
                }
            }
            if (recipe != null)
            {
                ProductionPace.Summary pace = script.history().performance().summary(recipe.name(), System.currentTimeMillis());
                if (pace != null)
                {
                    line("Recent attempts/h", Integer.toString(pace.recent));
                    if (config.showDetails())
                    {
                        line("Baseline attempts/h", Integer.toString(recipe.unitsHour));
                        line("Historical attempts/h", Integer.toString(pace.historical));
                        line("Recent cycles", Integer.toString(pace.samples));
                        line("Pace weight", config.adaptivePace() ? pace.weight + "%" : "Off");
                        line("Last cycle", pace.age < 0 ? "Clock changed" : elapsed(pace.age) + " ago");
                    }
                }
            }
            if (script.plannedBatch() > 0)
                line("Batch attempts", script.batchAttempts() + " / " + script.plannedBatch());
        }
        else if (!script.isProcessingMode() && script.getHops() > 0)
            line("World hops", String.format("%,d", script.getHops()));

        if (script.getFailures() > 0)
            line("Failures", Integer.toString(script.getFailures()));
        line("Location", script.getLocation());
        Instant started = plugin.getStarted();
        if (started != null)
        {
            long seconds = Math.max(0, Duration.between(started, Instant.now()).getSeconds());
            line("Runtime", String.format("%02d:%02d:%02d",
                    seconds / 3600, (seconds % 3600) / 60, seconds % 60));
        }

        return super.render(graphics);
    }
}
