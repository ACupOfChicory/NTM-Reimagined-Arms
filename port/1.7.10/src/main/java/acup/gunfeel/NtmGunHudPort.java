package acup.gunfeel;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGunHud;

/**
 * 1.7.10's NtmGunHud, no call of NTM's of its own (as NtmGunsPort): the ammo menu's reads are in AmmoLock.Reads
 * (AMMO_CHOICE), the HUD's in Hud.Reads (HUD). Both read on either side: no class of the client's
 */
final class NtmGunHudPort implements NtmGunHud {
    @Override
    public int menuRounds(Body holder, int hand, int[] out) {
        return AmmoLock.Reads.menuRounds(holder, hand, out);
    }

    @Override
    public int reserve(Body holder, int round) {
        return AmmoLock.Reads.reserve(holder, round);
    }

    @Override
    public int loadedRound(Body holder, int hand) {
        return AmmoLock.Reads.loadedRound(holder, hand);
    }

    @Override
    public boolean choiceStats(Body holder, int hand, float[] out) {
        return AmmoLock.Reads.choiceStats(holder, hand, out);
    }

    @Override
    public void roundStats(int round, float[] out) {
        AmmoLock.Reads.roundStats(round, out);
    }

    @Override
    public int hudBlocks(Body holder, int hand, int[] ints, float[] floats, Object[] objects, String[] texts) {
        return Hud.Reads.hudBlocks(holder, hand, ints, floats, objects, texts);
    }
}
