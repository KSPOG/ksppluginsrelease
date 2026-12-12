package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;

/** Match one inventory delta to a unique subset of verified, still-open GE debits. */
final class RefundGroup {
    final List<Trade> matches = new ArrayList<>();
    final long baseline;
    String reason;

    private static String ids(SlotBook book, String exclude) {
        TreeSet<String> ids = new TreeSet<>();
        for (Trade t : book.open) if (!t.id.equals(exclude)) ids.add(t.id);
        return String.join(",", ids);
    }

    RefundGroup(SlotBook book, Properties checkpoint, int world, long coins) {
        String expected = ids(book, null);
        long gp = -1;
        if (world > 0 && Integer.toString(world).equals(checkpoint.getProperty("reviewWorld"))
                && expected.equals(checkpoint.getProperty("reviewDebits")))
            gp = Long.parseLong(checkpoint.getProperty("reviewBalance", "-1"));
        baseline = gp;
        if (gp < 0 || gp >= coins) {
            reason = gp < 0 ? "No shared debit checkpoint" : "No inventory refund above " + gp;
            return;
        }
        for (Trade t : book.open) {
            // A sibling zero-fill debit can remain live. Include it in subset ambiguity
            // checks, but never release it, even when its amount is an exact match.
            boolean live = t.phase == Trade.Phase.BUYING && t.offerWorld == world
                    && t.purchased == 0 && t.cost == 0 && t.abortAt == 0 && !t.abortSent;
            if ((!OrphanRecovery.eligible(t) && !live) || !t.dispatched || t.submissionCoins < SlotBook.exposure(t)) {
                reason = "Unverified debit for " + t.name;
                return;
            }
        }
        // At most eight slots. Equal bids and overlapping sums must not share a refund.
        int selected = 0;
        for (int mask = 1; mask < (1 << book.open.size()); mask++) {
            long sum = 0;
            for (int i = 0; i < book.open.size(); i++)
                if ((mask & (1 << i)) != 0) sum += SlotBook.exposure(book.open.get(i));
            if (sum != coins - gp) continue;
            if (selected != 0) {
                reason = "Ambiguous refund of " + sum + " GP";
                return;
            }
            selected = mask;
        }
        for (int i = 0; i < book.open.size(); i++)
            if ((selected & (1 << i)) != 0) matches.add(book.open.get(i));
        if (matches.stream().anyMatch(t -> !OrphanRecovery.eligible(t))) {
            matches.clear();
            reason = "Refund overlaps an active bid";
            return;
        }
        if (matches.isEmpty()) reason = "Unmatched inventory change of " + (coins - gp) + " GP";
    }

    // Consume this exact amount in the same journal write as the archive, including on restart.
    void checkpoint(Properties row, SlotBook book, Trade resolved, int world) {
        Trade matched = matches.stream().filter(t -> t.id.equals(resolved.id)).findFirst().orElseThrow();
        row.setProperty("reviewBalance", Long.toString(baseline + SlotBook.exposure(matched)));
        row.setProperty("reviewDebits", ids(book, matched.id));
        row.setProperty("reviewWorld", Integer.toString(world));
    }

    static Properties evidence(Properties[] rows, SlotBook book, int world) {
        Properties result = new Properties();
        String expected = ids(book, null);
        for (int i = rows.length - 1; i >= 0; i--) {
            Properties row = rows[i];
            if (row.containsKey("reviewBalance")) return row;
            if ("REVIEW".equals(row.getProperty("state"))) continue;
            if ("BUYING".equals(row.getProperty("state"))
                    && expected.equals(row.getProperty("gpDebits"))
                    && Integer.toString(world).equals(row.getProperty("gpWorld"))) {
                Trade debit = Trade.read(row);
                long after = debit.submissionCoins - SlotBook.exposure(debit);
                if (debit.dispatched && after >= 0 && Long.toString(after).equals(row.getProperty("gpBalance"))) {
                    result.setProperty("reviewBalance", Long.toString(after));
                    result.setProperty("reviewDebits", expected);
                    result.setProperty("reviewWorld", Integer.toString(world));
                }
            }
            break;
        }
        return result;
    }
}
