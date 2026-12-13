package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import static net.runelite.client.plugins.microbot.kspstandaloneflipper.StandaloneFlipperJournal.Extra;

/** Bound to one account, independent of dashboard and script-window lifetimes. */
final class ResearchSettings {
    static final class Inputs {
        final String ids;
        final int manualGp; // Zero means follow inventory, never a cached inventory balance.

        Inputs(int[] items, int manualGp) {
            if (manualGp < 0) throw new IllegalArgumentException("Invalid virtual GP");
            PaperPortfolio.validate(items, manualGp == 0 ? items.length : manualGp);
            ids = Arrays.stream(items).mapToObj(Integer::toString).collect(Collectors.joining(","));
            this.manualGp = manualGp;
        }

        String encode() { return ids + "|" + manualGp; }

        static Inputs read(String raw) {
            int split = raw.indexOf('|');
            if (split < 1 || raw.length() > 110) throw new IllegalArgumentException("Invalid research inputs");
            int gp = Integer.parseInt(raw.substring(split + 1));
            Inputs inputs = new Inputs(ResearchPanel.parse(raw.substring(0, split), Integer.MAX_VALUE), gp);
            if (!raw.equals(inputs.encode())) throw new IllegalArgumentException("Invalid research inputs");
            return inputs;
        }
    }

    private final StandaloneFlipperJournal journal;
    private String previous;
    private volatile Inputs inputs;
    private volatile boolean invalid;
    private CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);
    private volatile CompletableFuture<Boolean> riskWrite;
    private ResearchPanel.Request change;

    ResearchSettings(StandaloneFlipperJournal journal, int[] fallback) {
        this.journal = journal;
        inputs = new Inputs(fallback, 0);
        try {
            previous = journal.extra(Extra.INPUTS);
            if (previous != null) inputs = Inputs.read(previous);
        } catch (IOException | RuntimeException bad) {
            invalid = true;
        }
    }

    Inputs inputs() { return inputs; }
    boolean invalid() { return invalid; }

    // Serialize focus, selection and close events without doing disk I/O on the EDT.
    synchronized CompletableFuture<Void> remember(Inputs next) {
        if (next.encode().equals(inputs.encode())) return writes;
        inputs = next;
        writes = writes.handleAsync((ignored, failure) -> {
            try {
                journal.checkpoint(Extra.INPUTS, previous, next.encode(), false);
                previous = next.encode();
                invalid = false;
                return null;
            } catch (IOException | RuntimeException bad) {
                invalid = true;
                throw new IllegalStateException("Research inputs could not be saved", bad);
            }
        });
        return writes;
    }

    boolean savingRisk() { return riskWrite != null; }

    // Arm the entry guard before the confirmed request leaves the EDT. Closing
    // the window cannot cancel a save or redirect it to a different account.
    synchronized boolean submit(ResearchPanel.Request request, int expectedLimit, Concentration expectedCaps) {
        if (savingRisk()) return false;
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        change = request;
        riskWrite = result;
        CompletableFuture.runAsync(() -> {
            try {
                journal.withRiskLock(() -> {
                    if (request.action == ResearchPanel.Action.LIMIT) {
                        if (expectedLimit >= 0 && journal.dailyLimit() != expectedLimit)
                            throw new IOException("Daily limit changed");
                        journal.dailyLimit(request.limit);
                    } else if (request.action == ResearchPanel.Action.CAPS) {
                        if (expectedCaps != null) {
                            Concentration current = Research.readCaps(journal);
                            if (current.item != expectedCaps.item || current.group != expectedCaps.group)
                                throw new IOException("Caps changed");
                        }
                        journal.extra(Extra.CAPS, "[" + request.caps.item + "," + request.caps.group + "]");
                    } else throw new IOException("Invalid settings request");
                });
                result.complete(true);
            } catch (IOException | RuntimeException failure) {
                result.complete(false);
            }
        });
        return true;
    }

    // Apply verified disk values on the script thread before lifting the entry guard.
    synchronized boolean consume(Research research) {
        if (riskWrite == null || !riskWrite.isDone()) return false;
        try {
            boolean success = riskWrite.join();
            if (change.action == ResearchPanel.Action.LIMIT) {
                research.lossLimit = success && journal.dailyLimit() == change.limit ? change.limit : -1;
            } else {
                research.caps = success ? change.caps : null;
                research.verifyCaps();
            }
        } finally {
            change = null;
            riskWrite = null;
        }
        return true;
    }
}
