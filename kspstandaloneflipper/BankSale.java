package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.Objects;

/** One explicit authorization, bound to the displayed account, world and live bank opening. */
final class BankSale {
    final String account, name, managedId;
    final int item, world, epoch, managedQuantity, target;
    final long stock, observed;
    final boolean existing;

    BankSale(StandaloneFlipperScript.View v, int item, String name, Trade managed, int target, long now) {
        this.item = item;
        this.name = name;
        account = v.name;
        epoch = v.bankEpoch;
        world = v.world;
        stock = v.bankItems.getOrDefault(item, 0L);
        managedId = managed == null ? null : managed.id;
        existing = managed == null || managed.bankUnits > 0;
        managedQuantity = managed == null ? 0 : managed.outstanding();
        this.target = target;
        observed = now;
    }

    static final class Request {
        final BankSale row;
        final int quantity;
        Request(BankSale row, int quantity) {
            this.row = row;
            this.quantity = quantity;
        }
    }

    boolean valid(StandaloneFlipperScript.View v, SlotBook book, int quantity, long now) {
        if (v == null || !v.freshBank || v.bank < 0 || v.historyOpen || epoch <= 0
                || epoch != v.bankEpoch || world != v.world || !Objects.equals(account, v.name)
                || now < observed || now - observed > 60000 || quantity <= 0 || quantity > stock
                || target <= 0 || (long) target * quantity > Integer.MAX_VALUE - v.coins
                || v.bankItems.getOrDefault(item, 0L) != stock || v.inventory.containsKey(item)
                || v.spaces < 2 || v.occupied.contains(item)
                || v.offers.values().stream().anyMatch(o -> o.item == item)
                || !book.safeForEntry(v)) return false;
        int free = v.capacity;
        for (int slot : v.offers.keySet()) if (slot < v.capacity) free--;
        if (managedId == null) return book.open.isEmpty() && free > 0;
        if (existing && book.open.size() != 1) return false;
        return free > book.open.stream().filter(t -> !t.recoveryHold() && (t.phase == Trade.Phase.HELD || t.stockReview())).count()
                && book.open.stream().anyMatch(t -> t.id.equals(managedId) && t.item == item
                        && t.bankedStock && t.phase == Trade.Phase.REVIEW && t.sell == target
                        && t.receiptWorld == world && t.bankStockBefore != null
                        && t.bankStockBefore == stock - quantity && t.outstanding() == quantity
                        && t.slot < v.capacity && quantity == managedQuantity);
    }

    Trade intent(int quantity, long now) {
        if (managedId != null || quantity <= 0 || quantity > stock) throw new IllegalArgumentException();
        Trade t = new Trade(item, name, quantity, 0, target, 0);
        t.bankUnits = quantity;
        t.bankedStock = true;
        t.bankStockBefore = stock - quantity;
        t.receiptStarted = now;
        t.receiptWorld = world;
        t.review("Bank sale - awaiting exact withdrawal");
        return t;
    }
}
