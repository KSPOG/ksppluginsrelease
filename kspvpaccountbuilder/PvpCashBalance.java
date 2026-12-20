package net.runelite.client.plugins.microbot.kspvpaccountbuilder;

/** Coin-only budget; an unavailable bank mirror is not evidence of an empty bank. */
final class PvpCashBalance
{
    final long carried, banked;
    final boolean bankKnown,bankLive;

    PvpCashBalance(long carried,long banked,boolean bankKnown)
    {
        this(carried,banked,bankKnown,false);
    }

    PvpCashBalance(long carried,long banked,boolean bankKnown,boolean bankLive)
    {
        this.carried=Math.max(0,carried);
        this.bankLive=bankKnown&&bankLive;
        this.bankKnown=bankKnown;
        this.banked=bankKnown?Math.max(0,banked):0;
    }

    long total()
    {
        return carried>Long.MAX_VALUE-banked?Long.MAX_VALUE:carried+banked;
    }
}
