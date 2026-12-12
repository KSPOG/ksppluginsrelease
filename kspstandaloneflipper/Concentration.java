package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.*;

/** Additional live limits. Zero leaves the existing strategy in control. */
final class Concentration {
    static final Concentration OFF = new Concentration(0, 0);
    final int item, group;

    Concentration(int item, int group) {
        if (item < 0 || item > 100 || group < 0 || group > 100)
            throw new IllegalArgumentException("Percentages must be between 0 and 100");
        this.item = item;
        this.group = group;
    }

    static final class Remaining {
        final long itemBudget, groupBudget;
        private final Map<String, Long> used = new HashMap<>();

        Remaining(Concentration caps, int capital, SlotBook book) {
            capital = Math.max(0, capital);
            itemBudget = caps.item == 0 ? Integer.MAX_VALUE : (long) capital * caps.item / 100;
            groupBudget = caps.group == 0 ? Integer.MAX_VALUE : (long) capital * caps.group / 100;
            if (caps.group != 0) for (Trade t : book.open)
                // A profitable partial sale cannot erase the cost of unsold units.
                used.merge(Research.category(t), Math.max(SlotBook.exposure(t), t.invested()), Long::sum);
        }

        long groupRoom(String name) {
            return Math.max(0, groupBudget - used.getOrDefault(Research.category(name), 0L));
        }

        int cash(String name) {
            return (int) Math.min(itemBudget, groupRoom(name));
        }
    }

    @Override public String toString() {
        return "Item " + (item == 0 ? "off" : item + "%") + " / category "
                + (group == 0 ? "off" : group + "%");
    }
}
