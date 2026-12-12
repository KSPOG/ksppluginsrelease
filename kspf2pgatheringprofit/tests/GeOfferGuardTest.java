package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;

public final class GeOfferGuardTest
{
    private interface Operation { void run() throws IOException; }

    private static void blocked(Operation operation) throws IOException
    {
        try { operation.run(); }
        catch (IOException expected) { return; }
        throw new AssertionError("Unsafe operation accepted");
    }

    public static void main(String[] args) throws Exception
    {
        Path dir = Files.createTempDirectory("offer-guard");
        try (GeOfferGuard first = new GeOfferGuard(); GeOfferGuard second = new GeOfferGuard())
        {
            blocked(() -> first.open(dir, -1));
            first.open(dir, 100);
            first.arm(0);
            blocked(() -> first.arm(2));
            first.close();
            first.open(dir, 100);
            assert first.interruptedSlot() == 0;
            first.clear();
            first.close();
            first.open(dir, 100);
            assert first.interruptedSlot() == -1; // restart between verified purchases
            first.arm(2);
            blocked(() -> first.open(dir, 101));
            blocked(() -> second.open(dir, 100));
            second.open(dir, 101);
            assert second.interruptedSlot() == -1;
            first.close();
            first.open(dir, 100);
            assert first.interruptedSlot() == 2;
            blocked(() -> first.arm(1));
            assert !first.confirmedEmpty(true, 100);
            assert !first.confirmedEmpty(false, 5100);
            assert !first.confirmedEmpty(true, 5200);
            assert !first.confirmedEmpty(true, 10200); // no observations during a long pause
            assert !first.confirmedEmpty(true, 12000);
            assert !first.confirmedEmpty(true, 14000);
            assert first.confirmedEmpty(true, 15200);
            assert !first.confirmedEmpty(false, 15400); // occupied while opening the bank
            assert !first.confirmedEmpty(true, 15500);
            assert !first.confirmedEmpty(true, 18000);
            assert first.confirmedEmpty(true, 20500);
            assert !first.confirmedEmpty(true, 23100); // stalled bank refresh
            assert !first.confirmedEmpty(true, 1000); // clock rollback
            first.clear();
            first.close();
            first.open(dir, 100);
            assert first.interruptedSlot() == -1;
            first.close();
            Files.write(dir.resolve("100.offer"), new byte[]{1, 0});
            blocked(() -> first.open(dir, 100));
            assert !KspF2pProfitGe.matchesSide(GrandExchangeAction.BUY, GrandExchangeOfferState.SOLD);
            assert KspF2pProfitGe.matchesSide(GrandExchangeAction.BUY, GrandExchangeOfferState.CANCELLED_BUY);
            assert !KspF2pProfitGe.matchesSide(GrandExchangeAction.SELL, GrandExchangeOfferState.BUYING);
        }
        Files.delete(dir.resolve("100.offer"));
        Files.delete(dir.resolve("101.offer"));
        Files.delete(dir);
        System.out.println("GE interruption, slot acknowledgement, direction, account isolation and locking passed.");
    }
}
