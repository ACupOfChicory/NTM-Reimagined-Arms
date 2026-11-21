package acup.gunfeel.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** alike: the former AiBots events (hurt, landed, died: told, mateDown) run dry for the stands' check of N07b: writes go to a journal */
final class AiBotsEventsOld {
    private AiBotsEventsOld() {
    }

    static final String TARGET_TAG = AiTeamsBase.TARGET_TAG; // alike
    static final double FOUGHT_NEAR = 32; // alike

    private static AiBot get(Entity e) { // alike: the registry through AiBots
        return AiBots.get(e);
    }

    private static boolean near(AiBot b, LivingEntity victim) { // alike: the former near
        return b.mob.distanceToSqr(victim) <= FOUGHT_NEAR * FOUGHT_NEAR;
    }

    // alike: the former fought, its count put back (the working call counts)
    private static TargetMemory.@org.jspecify.annotations.Nullable Contact foughtDry(ServerLevel level, LivingEntity victim, long tick) {
        TargetMemory.Contact c = AiBots.fought(level, victim, tick);
        if (c != null) AiBots.foughtPlaces--;
        return c;
    }

    // alike: the former hear, dry: what it would hear with
    private static void hearDry(AiBot b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        AiN07bAlike.dry("hear", b.mob.getId(), Double.doubleToRawLongBits(x), Double.doubleToRawLongBits(y), Double.doubleToRawLongBits(z),
                Double.doubleToRawLongBits(distance), tick, loud ? 1 : 0, hurt ? 1 : 0, Double.doubleToRawLongBits(error), Double.doubleToRawLongBits(min));
    }

    static void hurt(Mob mob, DamageSource source, float amount) {
        AiBot b = get(mob);
        if (b == null) return;
        Entity from = source.getEntity();
        if (from instanceof LivingEntity le && le != mob && AiTeams.own(mob, le)) {
            // alike: the friendly count and its trace are the working call's
            AiN07bAlike.branch(AiN07bAlike.Branch.OWN_HIT); // alike: hit
            return;
        }
        long tick = mob.level().getGameTime();
        // hurt by someone or something that went off, not by fire or a fall
        if (!(from != null || source.getDirectEntity() != null || source.getSourcePosition() != null)) AiN07bAlike.branch(AiN07bAlike.Branch.NO_SOURCE); // alike: hit
        if (from != null || source.getDirectEntity() != null || source.getSourcePosition() != null)
            AiN07bAlike.dry("hurt", mob.getId(), Float.floatToRawIntBits(amount / Math.max(1F, mob.getMaxHealth())), tick); // alike: journal
        Vec3 at = from != null ? from.position() : source.getSourcePosition();
        if (at == null) { AiN07bAlike.branch(AiN07bAlike.Branch.NO_PLACE); return; } // alike: hit
        if (from == null) AiN07bAlike.branch(AiN07bAlike.Branch.BLAST); // alike: hit
        hearDry(b, at.x, at.y, at.z, at.distanceTo(mob.position()), tick, true, true, 0.15, 2); // alike: journal
        // hurt by someone (a bullet, a beam, an arrow, a punch, their grenade): heard where they stand, and they may be
        // a target it lost; a blast no one set off is heard where it went off, and is not them
        AiN07bAlike.dry("shot", mob.getId(), from != null ? tick : Long.MIN_VALUE); // alike: journal
    }

    static void landed(LivingEntity victim, DamageSource source, float amount) {
        // alike: which way out, the same questions asked again (none writes)
        AiN07bAlike.branchNamed((amount <= 0 ? AiN07bAlike.Branch.LANDED_NONE : !(source.getEntity() instanceof Mob mm) ? AiN07bAlike.Branch.LANDED_NOT_MOB : mm == victim ? AiN07bAlike.Branch.LANDED_SELF : !fighter(victim) ? AiN07bAlike.Branch.LANDED_NOT_FIGHTER : AiTeams.own(mm, victim) ? AiN07bAlike.Branch.LANDED_OWN : get(mm) == null ? AiN07bAlike.Branch.LANDED_NOT_AI : AiN07bAlike.Branch.LANDED_HIT).name()); // alike: hit
        if (amount <= 0 || !(source.getEntity() instanceof Mob m) || m == victim || !fighter(victim) || AiTeams.own(m, victim)) return;
        AiBot b = get(m);
        if (b != null) AiN07bAlike.dry("hit", m.getId(), m.level().getGameTime()); // alike: journal
    }

    /**
     * Any living thing down: the AI mobs near it of its side lose heart, those it fought take it (an AI mob, a player
     * or a stand's target down near them, not of their side: AiConfidence)
     */
    static void died(LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        AiBots.PerLevel l = AiBots.ofLevel(level); // alike: the registry through AiBots
        if (l == null) { AiN07bAlike.branch(AiN07bAlike.Branch.NO_REGISTRY); return; } // alike: hit
        if (!fighter(victim)) { AiN07bAlike.branch(AiN07bAlike.Branch.NOT_FIGHTER); return; } // alike: hit
        long tick = level.getGameTime();
        // a supplier down: its stock stays where it fell (AiSupply)
        AiBot fallen = get(victim);
        if (fallen != null) AiN07bAlike.dry("supply", fallen.mob.getId(), tick); // alike: journal
        if (fallen != null) AiN07bAlike.dry("medic", fallen.mob.getId()); // alike: journal
        // its side's commander: where the side loses soldiers (AiCommander)
        if (fallen != null) AiN07bAlike.dry("commander", fallen.mob.getId(), tick); // alike: journal
        double r2 = AiConfidence.NEAR * AiConfidence.NEAR;
        AiBot nearest = null;
        double best = Double.MAX_VALUE;
        for (AiBot b : l.bots.values()) {
            Mob m = b.mob;
            if (m == victim || !m.isAlive()) continue;
            double d2 = m.distanceToSqr(victim);
            if (d2 > r2) continue;
            boolean own = AiTeams.own(m, victim);
            AiN07bAlike.dry("add", m.getId(), Float.floatToRawIntBits(own ? -AiConfidence.FRIEND_DOWN : AiConfidence.FOE_DOWN), tick); // alike: journal
            if (own && d2 < best) {
                best = d2;
                nearest = b;
            }
        }
        // the nearest of its side calls it out
        if (nearest != null) AiN07bAlike.dry("say", nearest.mob.getId(), tick); // alike: journal
        if (downTold()) told(level, l, victim, tick);
        if (mateDown()) mateDown(l, victim, tick);
    }

    /** the server setting: one of a side shot down, those of it that saw or heard it fall know of the foe that did it, heard where it shot from */
    static final String MATE_DOWN_KEY = "aiMateDownHeard"; // alike
    /** off only for the stands' "before" */
    static boolean mateDownOff_unused = true; // alike: the switch is core's (AiBotsBase.mateDown)
    /** a fall seen this far off at most, blocks (in sight), or heard this near (round a corner, through a door) */
    static final double MATE_SEEN = 16, MATE_HEARD = 8;
    /** the stands: those told of a foe so */
    static int matesDownHeard; // alike: the working call counts

    static boolean mateDown() {
        return AiBotsBase.mateDown && acup.gunfeel.ReaimTimes.flag(MATE_DOWN_KEY, true); // alike: core's switch
    }

    /**
     * One of a side shot down by a foe (the mob that hit it last, else whom the game credits): each AI mob of its side
     * that saw it fall (in sight within MATE_SEEN) or heard it (within MATE_HEARD) knows of that foe now, out of sight,
     * where the shot was heard from: where it stands, with the ear's error (hear). Not where it can see through walls
     * from: a sound's place, as a hurt one hears its own shooter. One already in its sight is left so.
     */
    private static void mateDown(AiBots.PerLevel l, LivingEntity victim, long tick) {
        LivingEntity by = victim.getLastHurtByMob();
        if (by == null || !AiTeams.enemy(victim, by)) { by = victim.getKillCredit(); if (by != null) AiN07bAlike.branch(AiN07bAlike.Branch.KILL_CREDIT); } // alike: hit
        if (by == null || by == victim || !by.isAlive() || !AiTeams.enemy(victim, by)) { AiN07bAlike.branch(AiN07bAlike.Branch.NO_FOE); return; } // alike: hit
        for (AiBot b : l.bots.values()) {
            Mob m = b.mob;
            if (m == victim || m == by || !m.isAlive() || !AiTeams.own(m, victim) || !AiTeams.enemy(m, by)) continue;
            double d = m.distanceTo(victim);
            AiN07bAlike.branchNamed((d > MATE_SEEN ? AiN07bAlike.Branch.MATE_FAR : d <= MATE_HEARD ? AiN07bAlike.Branch.MATE_HEARD : m.hasLineOfSight(victim) ? AiN07bAlike.Branch.MATE_SEEN : AiN07bAlike.Branch.MATE_HIDDEN).name()); // alike: hit
            if (d > MATE_SEEN || d > MATE_HEARD && !m.hasLineOfSight(victim)) continue;
            double sigma = Math.max(2, 0.15 * m.distanceTo(by));
            // alike: dry, no draw: what it would hear with, in the journal
            AiN07bAlike.dry("mate", m.getId(), by.getId(), Double.doubleToRawLongBits(by.getX()), Double.doubleToRawLongBits(by.getY()),
                    Double.doubleToRawLongBits(by.getZ()), Double.doubleToRawLongBits(sigma), tick); // alike: journal
        }
    }

    /** the server setting: a foe seen to fall is no more gone after, by the one that saw it nor by its squad */
    static final String DOWN_KEY = "aiDownTold"; // alike
    /** off only for the stands' "before" */
    static boolean downToldOff_unused = true; // alike: the switch is core's (AiBotsBase.downTold)
    /** the stands: foes seen to fall, and the squad mates told so that knew of the foe */
    static int seenDown, toldDown; // alike: the working call counts

    static boolean downTold() {
        return AiBotsBase.downTold && acup.gunfeel.ReaimTimes.flag(DOWN_KEY, true); // alike: core's switch
    }

    /**
     * A foe down that an AI mob had in sight: it forgets it (it does not wait for it where it fell, nor search for it),
     * and so does the rest of its squad (it tells them). One that did not see it fall and is in no such squad goes on
     * as before: a target out of sight, lost where it was last seen.
     */
    private static void told(ServerLevel level, AiBots.PerLevel l, LivingEntity victim, long tick) {
        int id = victim.getId();
        // fallen in a building: those that knew of it go in and through its rooms after all (AiBot.fought)
        TargetMemory.Contact place = null;
        for (AiBot b : l.bots.values()) {
            if (b.mob == victim || !b.mob.isAlive() || AiTeams.own(b.mob, victim)) continue;
            TargetMemory.Contact c = AiN07bAlike.forgot(b.mob.getId()) ? null : b.memory.contact(id); // alike: forgotten in this call
            if (c == null || c.state != TargetMemory.State.VISIBLE) continue;
            seenDown++;
            AiN07bAlike.forget(b.mob.getId(), id); // alike: journal, and forgotten in this call
            if (place == null) place = foughtDry(level, victim, tick); // alike: not counted
            if (place != null && near(b, victim)) AiN07bAlike.fought(b.mob.getId(), place); // alike: journal
            AiSquads.Squad s = AiSquads.of(b);
            if (s == null) continue;
            AiN07bAlike.branch(AiN07bAlike.Branch.TOLD_SQUAD); // alike: hit
            for (AiBot o : s.bots)
                if (o != b && !AiN07bAlike.forgot(o.mob.getId()) && o.memory.contact(id) != null) { // alike: forgotten in this call
                    toldDown++;
                    AiN07bAlike.forget(o.mob.getId(), id); // alike: journal, and forgotten in this call
                    if (place != null && near(o, victim)) AiN07bAlike.fought(o.mob.getId(), place); // alike: journal
                }
        }
    }

    /** one that fights: an AI mob, a player, a stand's target (not a cow) */
    private static boolean fighter(LivingEntity e) {
        return AiBots.get(e) != null || e instanceof Player || e.entityTags().contains(TARGET_TAG);
    }
}
