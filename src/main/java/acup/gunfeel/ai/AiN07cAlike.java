package acup.gunfeel.ai;

import java.util.List;

import net.minecraft.world.entity.LivingEntity;

/**
 * N07c's check (temporary): core's targets against the former code's (AiBotsTargetsOld), entity for entity by
 * reference, each time they are looked up; the former code's branches counted. Removed with the check.
 */
final class AiN07cAlike {
    enum Branch { PLAYER, PLAYER_DEAD, SPECTATOR, CREATIVE, TAGGED, TAGGED_DEAD, TAGGED_PLAYER, BOT_ADDED, BOT_THERE, BOT_NO_TEAM, BOT_DEAD }

    final long[] branches = new long[Branch.values().length];
    long looks, targets, differ;
    String first = "";

    void branch(Branch b) {
        branches[b.ordinal()]++;
    }

    void compare(List<LivingEntity> was, List<LivingEntity> now) {
        looks++;
        targets += now.size();
        boolean same = was.size() == now.size();
        for (int i = 0; same && i < was.size(); i++) same = was.get(i) == now.get(i);
        if (!same) {
            if (differ == 0) first = "former " + ids(was) + ", core " + ids(now);
            differ++;
        }
    }

    private static String ids(List<LivingEntity> l) {
        StringBuilder b = new StringBuilder("[");
        for (LivingEntity e : l) b.append(b.length() > 1 ? " " : "").append(e.getId());
        return b.append(']').toString();
    }

    boolean agrees() {
        return looks > 0 && differ == 0;
    }

    /** every branch of the former code taken */
    boolean complete() {
        for (long n : branches) if (n == 0) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        b.append(looks).append(" looks, ").append(targets).append(" targets, ").append(differ).append(" differ");
        if (differ > 0) b.append(" (first: ").append(first).append(')');
        b.append("; branches");
        for (Branch k : Branch.values()) b.append(' ').append(k.name().toLowerCase(java.util.Locale.ROOT)).append(' ').append(branches[k.ordinal()]);
        return b.toString();
    }
}
