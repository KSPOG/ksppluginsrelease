package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.WorldType;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.combat.Rs2Combat;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.player.Rs2Pvp;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Profit-first F2P combat mode. Independent of gathering's tool and node
 * state machine, so no combat target can trigger a mining/fishing bank action.
 *
 * GUIDE GP/h is not earned GP/h. Measured loot GP/h only credits inventory
 * increases after an owned-ground-item Take, using contemporary GE prices.
 * This intentionally excludes unsold/key-only loot and consumables.
 */
final class KspF2pCombatController
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pCombatController.class);
    private static final long ATTACK_ACK_MS = 1_300L;
    private static final long LOOT_ACK_MS = 10_000L;
    private static final long SELECT_INTERVAL_MS = 15_000L;

    private static final String[] MELEE_WEAPONS = {
        "Rune scimitar", "Adamant scimitar", "Mithril scimitar",
        "Black scimitar", "Steel scimitar", "Iron scimitar", "Bronze scimitar"
    };
    private static final int[] MELEE_LEVELS = {40, 30, 20, 10, 5, 1, 1};
    private static final String[] BOWS = {
        "Maple shortbow", "Willow shortbow", "Oak shortbow", "Shortbow"
    };
    private static final int[] BOW_LEVELS = {30, 20, 5, 1};
    private static final String[] ARROWS = {
        "Adamant arrow", "Mithril arrow", "Steel arrow", "Iron arrow", "Bronze arrow"
    };

    private volatile KspF2pGatheringProfitConfig config;
    private volatile CombatProfitMethod method;
    private volatile WorldPoint center;
    private volatile String status = "Selecting combat profit target";
    private volatile String gearDescription = "-";
    private volatile long grossLootGp;
    private volatile int lootedItems, failures;
    private long started, lastSelect, attackPendingUntil, lootPendingUntil, currentLootPrice;
    private long suppliesBlockedUntil, priceCacheAt;
    private final Map<Integer, Long> priceCache = new HashMap<>();
    private final Map<Integer, Integer> confirmedLoot = new HashMap<>();
    private final Map<Integer, Integer> pendingDeposit = new HashMap<>();
    private final Map<Integer, String> lootNames = new HashMap<>();
    private KspF2pProfitGe ge;
    private String pendingLootName;
    private int pendingLootId = -1, pendingLootBefore;
    private String pendingEquipment;
    private long pendingEquipDispatchedAt;
    private int pendingEquipAttempts;
    private boolean gearBlocked, bankingForLoot, checkedStarterWeapon;

    void start(KspF2pGatheringProfitConfig config, KspF2pProfitGe ge)
    {
        this.config = config;
        this.ge = ge;
        confirmedLoot.clear();
        pendingDeposit.clear();
        lootNames.clear();
        method = null;
        center = null;
        status = "Selecting combat profit target";
        gearDescription = "-";
        started = System.currentTimeMillis();
        lastSelect = attackPendingUntil = lootPendingUntil = grossLootGp = currentLootPrice = 0L;
        suppliesBlockedUntil = priceCacheAt = 0L;
        priceCache.clear();
        lootedItems = failures = 0;
        pendingLootId = -1;
        pendingEquipment = null;
        pendingEquipDispatchedAt = 0L;
        pendingEquipAttempts = 0;
        gearBlocked = false;
        bankingForLoot = false;
        checkedStarterWeapon = false;
    }

    void reset()
    {
        config = null;
        ge = null;
        confirmedLoot.clear();
        pendingDeposit.clear();
        lootNames.clear();
        method = null;
        center = null;
        pendingLootId = -1;
        pendingEquipment = null;
        gearBlocked = false;
        status = "Stopped";
        gearDescription = "-";
    }

    void tick()
    {
        if (config == null) return;
        if (config.avoidWilderness() &&
                (Rs2Pvp.isInWilderness()
                        || WorldType.isPvpWorld(Microbot.getClient().getWorldType())
                        || WorldType.isDeadmanWorld(Microbot.getClient().getWorldType())))
        {
            status = "PvP/Wilderness blocked by Avoid Wilderness";
            return;
        }
        long now = System.currentTimeMillis();
        if (completeLootPickup(now)) return;

        if (method == null || (config.combatTarget() == KspF2pGatheringProfitConfig.CombatTarget.AUTO
                && now - lastSelect >= SELECT_INTERVAL_MS
                && !Rs2Combat.inCombat() && !Rs2Player.isInteracting()))
        {
            selectMethod(now);
        }
        if (method == null) return;
        if (gearBlocked)
        {
            status = "Combat gear unavailable - configure bank / restart";
            return;
        }
        // Keep retrying supply shortages, but not every 600ms.
        if (suppliesBlockedUntil > now && !Rs2Inventory.hasItem(config.combatFood())) return;
        suppliesBlockedUntil = 0L;

        int hp = Rs2Player.getBoostedSkillLevel(Skill.HITPOINTS);
        int maxHp = Rs2Player.getRealSkillLevel(Skill.HITPOINTS);
        int eatAt = Math.max(1, maxHp * config.combatEatAtPercent() / 100);
        if (hp > 0 && maxHp > 0 && hp <= eatAt)
        {
            // Do not continue fighting or attempt a long bank walk at near-death HP.
            if (hp <= Math.max(2, maxHp / 5) && !Rs2Inventory.hasItem(config.combatFood()))
            {
                status = "Critical HP and no food - manual intervention needed";
                return;
            }
            if (Rs2Inventory.hasItem(config.combatFood()))
            {
                status = "Eating " + config.combatFood();
                String action = "Jug of wine".equalsIgnoreCase(config.combatFood()) ? "Drink" : "Eat";
                Rs2Inventory.interact(config.combatFood(), action);
                return;
            }
            status = "Low HP; banking for food";
            if (!prepareLoadout(true)) return;
            // Do not attack until supplies are available.
            if (!Rs2Inventory.hasItem(config.combatFood())) return;
        }

        // An equipment dispatch belongs to its own game tick. Never
        // open the bank again immediately after clicking Wield/Wear.
        if (pendingEquipment != null)
        {
            equipPendingItem();
            return;
        }

        if (Rs2Bank.isOpen() || !loadoutReady())
        {
            prepareLoadout(false);
            return;
        }

        if (Rs2Inventory.isFull())
        {
            bankLoot();
            return;
        }

        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        if (center != null && (player.getPlane() != center.getPlane()
                || player.distanceTo2D(center) > config.combatAreaRadius()))
        {
            status = "Walking to " + method.npcName;
            if (!Rs2Player.isMoving() && Rs2Walker.getCurrentTarget() == null)
                Rs2Walker.walkTo(center, Math.min(4, config.combatAreaRadius()));
            return;
        }

        if (Rs2Player.isInCombat() || Rs2Combat.inCombat()
                || Rs2Player.isInteracting()) { status = "Fighting " + method.npcName; return; }
        if (lootNearby(now)) return;
        if (now < attackPendingUntil || Rs2Player.isMoving()) return;

        Rs2NpcModel npc = findTarget();
        if (npc == null)
        {
            status = "Waiting for " + method.npcName + " near combat area";
            return;
        }
        status = "Attacking " + method.npcName;
        if (npc.click("Attack")) attackPendingUntil = now + ATTACK_ACK_MS;
        else failures++;
    }

    private void selectMethod(long now)
    {
        CombatProfitMethod selected = previewAutoCandidate();
        int combat = combatLevel();
        int ranged = Rs2Player.getRealSkillLevel(Skill.RANGED);
        lastSelect = now;
        if (selected == null)
        {
            method = null;
            status = "No safe combat target (combat " + combat + ", ranged " + ranged + ")";
            return;
        }
        if (combat < selected.recommendedCombat)
        {
            status = "Recommended combat " + selected.recommendedCombat
                    + "+ for " + selected.npcName + " (current " + combat + ")";
            method = null;
            return;
        }
        if (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED
                && ranged < selected.recommendedRanged)
        {
            status = "Recommended Ranged " + selected.recommendedRanged
                    + "+ for " + selected.npcName;
            method = null;
            return;
        }
        if (selected != method)
        {
            method = selected;
            center = selected.simpleSurfaceLocation ? selected.location : null;
            attackPendingUntil = 0L;
            bankingForLoot = false;
            checkedStarterWeapon = false;
            gearBlocked = false;
            pendingEquipment = null;
            LOG.info("KSP F2P combat selected | method={} combat={} ranged={} style={} guideGpHour={} location={} areaMode={}",
                    selected.name(), combat, ranged, config.combatStyle(),
                    selected.guideGpHour, center, center == null ? "nearby-only" : "surface");
            status = "Selected " + selected.npcName;
            gearDescription = recommendedGear();
        }
    }

    /** A selection preview shared by COMBAT and the cross-skill AUTO planner. */
    CombatProfitMethod previewAutoCandidate()
    {
        if (config == null) return null;
        final int combat = combatLevel();
        final int ranged = Rs2Player.getRealSkillLevel(Skill.RANGED);
        if (combat <= 0) return null;

        CombatProfitMethod forced = CombatProfitMethod.selected(config.combatTarget());
        if (forced != null)
        {
            if (combat < forced.recommendedCombat ||
                    (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED &&
                            ranged < forced.recommendedRanged)) return null;
            if (config.skillMode() == KspF2pGatheringProfitConfig.SkillMode.AUTO &&
                    !forced.simpleSurfaceLocation && !npcNearby(forced)) return null;
            return forced;
        }

        CombatProfitMethod best = null;
        for (CombatProfitMethod candidate : CombatProfitMethod.values())
        {
            if (combat < candidate.recommendedCombat) continue;
            if (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED &&
                    ranged < candidate.recommendedRanged) continue;
            if (!candidate.simpleSurfaceLocation && !npcNearby(candidate)) continue;
            if (!config.combatAllowDangerousAuto() && dangerousAutoTarget(candidate)) continue;
            if (!suppliesForAuto(candidate)) continue;
            if (best == null || priority(candidate) > priority(best)) best = candidate;
        }
        return best;
    }

    private boolean suppliesForAuto(CombatProfitMethod candidate)
    {
        // AUTO may always start with chickens, but cannot select higher-risk
        // fights that will immediately stall with no banked food.
        if (candidate != CombatProfitMethod.CHICKENS
                && !Rs2Inventory.hasItem(config.combatFood())
                && !Rs2Bank.hasItem(config.combatFood())) return false;
        if (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED)
            return hasBowAndArrows();
        return true;
    }

    private boolean hasBowAndArrows()
    {
        boolean bow = wearingBow();
        if (!bow)
            for (String item : BOWS)
                bow |= Rs2Inventory.hasItem(item) || Rs2Bank.hasItem(item);
        boolean arrows = wearingArrows();
        if (!arrows)
            for (String item : ARROWS)
                arrows |= Rs2Inventory.hasItem(item) || Rs2Bank.hasItem(item);
        return bow && arrows;
    }

    /** Conservative gross-profit heuristic, not a promise of net income. */
    int projectedProfitPerHour(CombatProfitMethod candidate)
    {
        if (candidate == null) return 0;
        if (candidate == CombatProfitMethod.COWS)
            return (int) Math.min(Integer.MAX_VALUE, 120L * priceForItem(1739));
        if (candidate == CombatProfitMethod.CHICKENS)
            return (int) Math.min(Integer.MAX_VALUE, 300L * priceForItem(314));
        return Math.max(0, (int) (candidate.guideGpHour * .75));
    }

    private long priceForItem(int id)
    {
        WikiPrice price = Rs2GrandExchange.getRealTimePrices(id);
        if (price == null) return 0;
        int sell = Math.min(price.buyPrice, price.sellPrice);
        if (sell <= 0) sell = Math.max(price.buyPrice, price.sellPrice);
        return Math.max(0, sell);
    }

    private boolean dangerousAutoTarget(CombatProfitMethod candidate)
    {
        switch (candidate)
        {
            case OGRESSES:
            case OGRE_SHAMANS:
            case ANKOU:
            case CHAOS_DWARVES:
            case LESSER_DEMONS:
            case DARK_WIZARDS:
                return true;
            default:
                return false;
        }
    }

    private int priority(CombatProfitMethod candidate)
    {
        // Used to rank candidates, NOT shown as a realistic GP/hour estimate.
        return candidate.guideGpHour / 1000 + candidate.recommendedCombat / 5;
    }

    private boolean npcNearby(CombatProfitMethod candidate)
    {
        return Microbot.getRs2NpcCache().query()
                .where(npc -> candidate.matchesNpc(npc.getName()))
                .where(npc -> !npc.isDead())
                .nearestOnClientThread(config.combatAreaRadius()) != null;
    }

    private Rs2NpcModel findTarget()
    {
        WorldPoint player = Rs2Player.getWorldLocation();
        return Microbot.getRs2NpcCache().query()
                .where(npc -> method.matchesNpc(npc.getName()))
                .where(npc -> !npc.isDead())
                .where(npc -> !npc.isInteracting() || npc.isInteractingWithPlayer())
                .where(npc -> npc.getHealthRatio() < 0 || npc.isInteractingWithPlayer())
                .where(npc -> center == null || npc.getWorldLocation().distanceTo2D(center)
                        <= config.combatAreaRadius())
                .where(npc -> player != null && npc.getWorldLocation().getPlane() == player.getPlane())
                .nearestOnClientThread(config.combatAreaRadius()) ;
    }

    private boolean lootNearby(long now)
    {
        Rs2TileItemModel loot = Microbot.getRs2TileItemCache().query()
                .fromWorldView()
                .where(item -> item != null && !item.isDespawned())
                .where(Rs2TileItemModel::isLootAble)
                .where(Rs2TileItemModel::isOwned)
                .within(config.combatLootRadius())
                .where(item -> method.preferredDrop(item.getName())
                        || worth(item) * Math.max(1, item.getQuantity()) >= config.combatMinLootGp())
                .where(item -> center == null || item.getWorldLocation().distanceTo2D(center)
                        <= config.combatAreaRadius())
                .nearestOnClientThread(config.combatLootRadius());
        if (loot == null) return false;

        if (Rs2Inventory.isFull() && !(loot.isStackable() && Rs2Inventory.hasItem(loot.getId())))
            return false;

        pendingLootId = loot.getId();
        pendingLootName = loot.getName();
        pendingLootBefore = Rs2Inventory.count(pendingLootId);
        currentLootPrice = worth(loot);
        status = "Taking " + loot.getName();
        if (!loot.pickup())
        {
            pendingLootId = -1;
            failures++;
            return false;
        }
        lootPendingUntil = now + LOOT_ACK_MS;
        return true;
    }

    private boolean completeLootPickup(long now)
    {
        if (pendingLootId < 0) return false;
        int gained = Rs2Inventory.count(pendingLootId) - pendingLootBefore;
        if (gained > 0)
        {
            grossLootGp += gained * currentLootPrice;
            lootedItems += gained;
            if (pendingLootId != 995)
            {
                confirmedLoot.merge(pendingLootId, gained, Integer::sum);
                lootNames.put(pendingLootId, pendingLootName);
            }
            pendingLootId = -1;
            return false;
        }
        if (now < lootPendingUntil)
        {
            status = Rs2Player.isMoving() ? "Walking to owned loot" : "Waiting for Take";
            return true;
        }
        pendingLootId = -1;
        return false;
    }

    private long worth(Rs2TileItemModel item)
    {
        // Coins are currency rather than an exchange-priced item.
        if (item.getId() == 995) return 1L;
        long now = System.currentTimeMillis();
        if (priceCacheAt == 0L || now - priceCacheAt >= 60_000L)
        {
            priceCache.clear();
            priceCacheAt = now;
        }
        Long cached = priceCache.get(item.getId());
        if (cached != null) return cached;
        WikiPrice price = Rs2GrandExchange.getRealTimePrices(item.getId());
        int sell = 0;
        if (price != null)
        {
            sell = Math.min(price.buyPrice, price.sellPrice);
            if (sell <= 0) sell = Math.max(price.buyPrice, price.sellPrice);
        }
        // Unit price: the confirmed inventory delta is multiplied only once.
        long value = Math.max(0, sell);
        priceCache.put(item.getId(), value);
        return value;
    }

    private void queueEquip(String name)
    {
        pendingEquipment = name;
        pendingEquipAttempts = 0;
        pendingEquipDispatchedAt = 0L;
    }

    private void equipPendingItem()
    {
        if (pendingEquipment == null) return;
        if (Rs2Bank.isOpen())
        {
            Rs2Bank.closeBank();
            return;
        }
        // The game can acknowledge the click one or more ticks before the
        // equipment container updates. Never treat a dispatched click as
        // confirmation or immediately return to the bank.
        if (Rs2Equipment.isWearing(pendingEquipment))
        {
            LOG.info("KSP F2P combat gear confirmed | item={}", pendingEquipment);
            pendingEquipment = null;
            pendingEquipDispatchedAt = 0L;
            return;
        }
        if (!Rs2Inventory.hasItem(pendingEquipment))
        {
            if (pendingEquipDispatchedAt > 0L
                    && System.currentTimeMillis() - pendingEquipDispatchedAt < 3_000L)
            {
                status = "Waiting for equipped gear";
                return;
            }
            LOG.warn("KSP F2P combat equip failed: item not in inventory or equipment | item={}", pendingEquipment);
            gearBlocked = true;
            return;
        }
        long now = System.currentTimeMillis();
        if (pendingEquipDispatchedAt > 0L && now - pendingEquipDispatchedAt < 2_500L)
        {
            status = "Waiting for Wield/Wear acknowledgement";
            return;
        }
        if (pendingEquipAttempts >= 3)
        {
            LOG.warn("KSP F2P combat equip failed after {} attempts | item={}",
                    pendingEquipAttempts, pendingEquipment);
            gearBlocked = true;
            return;
        }
        status = "Equipping " + pendingEquipment;
        boolean clicked = Rs2Inventory.interact(pendingEquipment, "Wield")
                || Rs2Inventory.interact(pendingEquipment, "Wear");
        pendingEquipAttempts++;
        pendingEquipDispatchedAt = now;
        if (!clicked) failures++;
    }

    private boolean loadoutReady()
    {
        // A level-one chicken account can fight unarmed, but first attempt
        // to acquire its best accessible weapon once at the bank.
        if (isRanged() && !wearingBow()) return false;
        if (config.combatAutoGear() && !isRanged()
                && !Rs2Equipment.isWearing(EquipmentInventorySlot.WEAPON)
                && (method != CombatProfitMethod.CHICKENS || !checkedStarterWeapon))
            return false;
        if (isRanged() && !wearingArrows()) return false;
        if (method != CombatProfitMethod.CHICKENS && !Rs2Inventory.hasItem(config.combatFood()))
            return false;
        return true;
    }

    private boolean prepareLoadout(boolean emergency)
    {
        if (!Rs2Bank.isOpen())
        {
            status = "Banking for combat food and gear";
            KspF2pProfitBank.open();
            return false;
        }
        if (bankingForLoot || Rs2Inventory.emptySlotCount() < 4)
            depositLootAtBank();
        bankingForLoot = false;

        if (isRanged() && !config.combatAutoGear() && !wearingBow())
        {
            status = "Equip a shortbow before using Ranged mode";
            gearBlocked = true;
            Rs2Bank.closeBank();
            return false;
        }

        if (config.combatAutoGear()
                && !(isRanged() ? wearingBow() : Rs2Equipment.isWearing(EquipmentInventorySlot.WEAPON))
                && pendingEquipment == null)
        {
            String weapon = bestAvailableWeapon(isRanged());
            if (weapon != null)
            {
                if (!Rs2Inventory.hasItem(weapon))
                {
                    status = "Withdrawing " + weapon;
                    Rs2Bank.withdrawX(weapon, 1, true);
                    return false;
                }
                queueEquip(weapon);
                Rs2Bank.closeBank();
                return false;
            }
            if (method != CombatProfitMethod.CHICKENS || isRanged())
            {
                LOG.warn("KSP F2P combat missing suitable weapon | style={} method={}", config.combatStyle(), method);
                status = "No usable combat weapon in bank";
                gearBlocked = true;
                Rs2Bank.closeBank();
                return false;
            }
            checkedStarterWeapon = true;
        }

        if (isRanged() && !wearingArrows())
        {
            for (String arrow : ARROWS)
            {
                if (Rs2Inventory.hasItem(arrow))
                {
                    queueEquip(arrow);
                    Rs2Bank.closeBank();
                    return false;
                }
                if (Rs2Bank.hasItem(arrow))
                {
                    status = "Withdrawing " + arrow;
                    Rs2Bank.withdrawAll(arrow);
                    return false;
                }
            }
            LOG.warn("KSP F2P combat missing compatible arrows | method={}", method);
            status = "No arrows available in bank";
            gearBlocked = true;
            Rs2Bank.closeBank();
            return false;
        }

        int food = Rs2Inventory.count(config.combatFood());
        if (food < 6 && Rs2Bank.hasItem(config.combatFood()))
        {
            status = "Withdrawing food: " + config.combatFood();
            Rs2Bank.withdrawX(config.combatFood(), 12, true);
            return false;
        }
        if (food <= 0 && method != CombatProfitMethod.CHICKENS)
        {
            status = "Missing food: " + config.combatFood() + " (bank empty; retry in 30s)";
            suppliesBlockedUntil = System.currentTimeMillis() + 30_000L;
            Rs2Bank.closeBank();
            return false;
        }

        Rs2Bank.closeBank();
        status = emergency ? "Combat food restored" : "Combat loadout ready";
        return false;
    }

    private boolean isRanged()
    {
        if (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.RANGED) return true;
        if (config.combatStyle() == KspF2pGatheringProfitConfig.CombatStyle.MELEE) return false;
        int ranged = Rs2Player.getRealSkillLevel(Skill.RANGED);
        int melee = Math.max(Rs2Player.getRealSkillLevel(Skill.ATTACK),
                             Rs2Player.getRealSkillLevel(Skill.STRENGTH));
        return method != null && ranged >= Math.max(20, method.recommendedRanged)
                && ranged >= melee + 10 && hasBowAndArrows();
    }

    private boolean wearingBow()
    {
        for (String bow : BOWS)
            if (Rs2Equipment.isWearing(bow)) return true;
        return false;
    }

    private boolean wearingArrows()
    {
        for (String arrow : ARROWS)
            if (Rs2Equipment.isWearing(arrow)) return true;
        return false;
    }

    private String bestAvailableWeapon(boolean ranged)
    {
        String[] names = ranged ? BOWS : MELEE_WEAPONS;
        int[] levels = ranged ? BOW_LEVELS : MELEE_LEVELS;
        int skill = Rs2Player.getRealSkillLevel(ranged ? Skill.RANGED : Skill.ATTACK);
        for (int i = 0; i < names.length; i++)
            if (skill >= levels[i] && (Rs2Inventory.hasItem(names[i]) || Rs2Bank.hasItem(names[i])))
                return names[i];
        return null;
    }

    private void bankLoot()
    {
        status = "Banking combat loot";
        bankingForLoot = true;
        if (!Rs2Bank.isOpen())
        {
            KspF2pProfitBank.open();
            return;
        }
        depositLootAtBank();
        bankingForLoot = false;
        Rs2Bank.closeBank();
    }

    private void depositLootAtBank()
    {
        if (ge != null && config.geAutoTrade() && config.geAutoSell())
        {
            for (Map.Entry<Integer, Integer> entry : confirmedLoot.entrySet())
            {
                int carried = Rs2Inventory.itemQuantity(entry.getKey());
                int qty = Math.min(carried, entry.getValue());
                if (qty > 0) pendingDeposit.put(entry.getKey(), qty);
            }
        }
        List<Integer> keep = new ArrayList<>();
        for (Rs2ItemModel item : Rs2Inventory.all())
        {
            String name = item.getName();
            if (name == null) continue;
            boolean supplied = name.equalsIgnoreCase(config.combatFood()) || name.toLowerCase(Locale.ROOT).endsWith(" arrow");
            for (String weapon : MELEE_WEAPONS) supplied |= name.equalsIgnoreCase(weapon);
            for (String bow : BOWS) supplied |= name.equalsIgnoreCase(bow);
            if (supplied) keep.add(item.getId());
        }
        if (keep.isEmpty()) Rs2Bank.depositAll();
        else Rs2Bank.depositAllExcept(keep.toArray(new Integer[0]));
    }

    void appendCarriedSales(Map<Integer, Integer> carried)
    {
        for (Map.Entry<Integer, Integer> entry : confirmedLoot.entrySet())
            carried.merge(entry.getKey(), Math.max(0, entry.getValue()), Math::max);
    }

    void flushConfirmedDeposits()
    {
        if (ge == null || config == null || pendingDeposit.isEmpty()) return;
        for (Map.Entry<Integer, Integer> entry : new HashMap<>(pendingDeposit).entrySet())
        {
            int id = entry.getKey();
            int original = entry.getValue();
            int remaining = Rs2Inventory.itemQuantity(id);
            if (remaining < original)
            {
                int deposited = original - remaining;
                String name = lootNames.get(id);
                if (name != null && !name.isEmpty())
                    ge.recordSale(id, name, deposited);
                confirmedLoot.merge(id, -deposited, Integer::sum);
                pendingDeposit.remove(id);
            }
        }
    }

    private int combatLevel()
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() ->
                Microbot.getClient() == null || Microbot.getClient().getLocalPlayer() == null
                        ? 0 : Microbot.getClient().getLocalPlayer().getCombatLevel()).orElse(0);
    }

    String status() { return status; }
    String methodName() { return method == null ? "-" : method.name(); }
    String location() { return KspF2pProfitLocationNames.combat(center, method); }
    private String recommendedGear()
    {
        if (isRanged())
            return Rs2Player.getRealSkillLevel(Skill.RANGED) >= 40
                    ? "Maple bow / green d'hide" : "Shortbow / leather";
        int defence = Rs2Player.getRealSkillLevel(Skill.DEFENCE);
        if (defence >= 40) return "Rune / scimitar";
        if (defence >= 30) return "Adamant / scimitar";
        if (defence >= 20) return "Mithril / scimitar";
        return "Iron / scimitar";
    }
    String gearHint() { return gearDescription; }
    int guideGpHour() { return method == null ? 0 : method.guideGpHour; }
    int measuredLootGpHour()
    {
        return (int) Math.min(Integer.MAX_VALUE,
                grossLootGp * 3_600_000L / Math.max(1, System.currentTimeMillis() - started));
    }
    long grossLootGp() { return grossLootGp; }
    int lootedItems() { return lootedItems; }
    int failures() { return failures; }
}
