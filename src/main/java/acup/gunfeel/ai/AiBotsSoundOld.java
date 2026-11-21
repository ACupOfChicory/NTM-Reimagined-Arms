package acup.gunfeel.ai;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** alike: the former AiBots hearing (sound, bystander, hear) run dry for the stands' check of N07a: hear writes a journal */
final class AiBotsSoundOld {
    private AiBotsSoundOld() {
    }

    static final double OWN_SOUND = 1.5; // alike: the former constants
    static final double UNSEEN_SOUND = 2.0; // alike
    static final double LOUD = 24; // alike
    static final double SHOT_SOUND = 3; // alike
    static final String TARGET_TAG = AiTeamsBase.TARGET_TAG; // alike

    static void sound(ServerLevel level, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume) {
        AiBots.PerLevel l = AiBots.ofLevel(level); // alike: the registry through AiBots
        if (l == null || l.bots.isEmpty()) { AiN07aAlike.hit(AiN07aAlike.Branch.EMPTY); return; } // alike: hit
        switch (source) {
            case MUSIC, RECORDS, AMBIENT, WEATHER, UI, VOICE -> {
                AiN07aAlike.hit(AiN07aAlike.Branch.SOURCE_OFF); // alike: hit
                return;
            }
            default -> {
            }
        }
        // a quiet sound (a step plays at 0.15) does not carry as far as the game lets players hear it
        double range = sound.value().getRange(volume) * (volume < 1 ? Math.sqrt(volume) : 1);
        // a player in creative or spectator is not seen, nor heard: the sounds about them (steps, shots) go unheard
        for (Player p : level.players()) {
            if (!p.isCreative() && !p.isSpectator()) continue;
            double dx = p.getX() - x, dy = p.getY() + 1 - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz < UNSEEN_SOUND * UNSEEN_SOUND) { AiN07aAlike.hit(AiN07aAlike.Branch.UNSEEN); return; } // alike: hit
        }
        // an AI mob's own sound (its steps, its shots): heard only by those that fight it
        AiBot from = null;
        for (AiBot b : l.bots.values()) {
            double dx = b.mob.getX() - x, dy = b.mob.getY() - y, dz = b.mob.getZ() - z;
            if (dx * dx + dy * dy + dz * dz < OWN_SOUND * OWN_SOUND) {
                from = b;
                AiN07aAlike.hit(AiN07aAlike.Branch.OWN_MOB); // alike: hit
                break;
            }
        }
        // a player's own sound (steps, shots): no news to the AI mobs of its team
        Player fromPlayer = null;
        if (from == null) for (Player p : level.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double dx = p.getX() - x, dy = p.getY() + 1 - y, dz = p.getZ() - z;
            if (dx * dx + dy * dy + dz * dz < UNSEEN_SOUND * UNSEEN_SOUND) {
                fromPlayer = p;
                AiN07aAlike.hit(AiN07aAlike.Branch.OWN_PLAYER); // alike: hit
                break;
            }
        }
        // a shot landing (no mob or player by it): the one who fired it made it; a creative or spectating player's
        // goes unheard, an AI mob's is heard by those that fight it, a player's is no news to its team
        if (from == null && fromPlayer == null) {
            Entity shooter = null;
            double best = SHOT_SOUND * SHOT_SOUND;
            for (net.minecraft.world.entity.projectile.Projectile pr : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                    new net.minecraft.world.phys.AABB(x - SHOT_SOUND, y - SHOT_SOUND, z - SHOT_SOUND, x + SHOT_SOUND, y + SHOT_SOUND, z + SHOT_SOUND))) {
                double d = pr.distanceToSqr(x, y, z);
                if (pr.getOwner() != null && d < best) {
                    best = d;
                    shooter = pr.getOwner();
                }
            }
            if (shooter instanceof Player p && (p.isCreative() || p.isSpectator())) { AiN07aAlike.hit(AiN07aAlike.Branch.SHOT_PLAYER_UNSEEN); return; } // alike: hit
            if (shooter instanceof Player p) { fromPlayer = p; AiN07aAlike.hit(AiN07aAlike.Branch.SHOT_PLAYER); } // alike: hit
            else if (shooter instanceof Mob m) { from = l.bots.get(m.getId()); AiN07aAlike.hit(from != null ? AiN07aAlike.Branch.SHOT_MOB : AiN07aAlike.Branch.SHOT_NONE); } // alike: hit
            else AiN07aAlike.hit(AiN07aAlike.Branch.SHOT_NONE); // alike: hit
        }
        // made by a creature nobody fights (a cow's call, a chicken's steps, a zombie's groan: a creature's sound, not
        // a blast's or a block's): no news. Heard, they
        // turned to each, all the time, by a farm (stand: up to 30 degrees a tick, 4 a tick on average)
        if (from == null && fromPlayer == null && (source == SoundSource.NEUTRAL || source == SoundSource.HOSTILE)) {
            boolean by = bystander(level, x, y, z); // alike: no bench timing
            if (by) { AiN07aAlike.hit(AiN07aAlike.Branch.BYSTANDER); return; } // alike: hit
            AiN07aAlike.hit(AiN07aAlike.Branch.CREATURE_HEARD); // alike: hit
        }
        long tick = level.getGameTime();
        boolean loud = range >= LOUD;
        // alike: the stands' watcher is the working call's
        for (AiBot b : l.bots.values()) {
            if (from != null && !AiTeams.enemy(b.mob, from.mob)) { AiN07aAlike.hit(AiN07aAlike.Branch.NOT_ENEMY); continue; } // alike: hit
            if (fromPlayer != null && AiTeams.own(b.mob, fromPlayer)) { AiN07aAlike.hit(AiN07aAlike.Branch.OWN_TEAM); continue; } // alike: hit
            double reach = range * b.profile.hearing();
            double dx = b.mob.getX() - x, dy = b.mob.getY() - y, dz = b.mob.getZ() - z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > reach * reach) { AiN07aAlike.hit(AiN07aAlike.Branch.FAR); continue; } // alike: hit
            AiN07aAlike.hit(AiN07aAlike.Branch.HEARD); // alike: hit
            hear(b, x, y, z, Math.sqrt(d2), tick, loud, false, 0.08, 1);
        }
    }

    /** a living thing by the sound (OWN_SOUND) that is no player, no AI mob and no stand's target: it made it */
    private static boolean bystander(ServerLevel level, double x, double y, double z) {
        double r = OWN_SOUND;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(x - r, y - r, z - r, x + r, y + r, z + r)))
            if (!(e instanceof Player) && AiBots.get(e) == null && !e.entityTags().contains(TARGET_TAG) && e.distanceToSqr(x, y, z) < r * r) return true;
        return false;
    }

    /** error: the ear's error as a part of the distance (at least min blocks), across */
    static void hear(AiBot b, double x, double y, double z, double distance, long tick, boolean loud, boolean hurt, double error, double min) {
        // alike: dry, no draw and no memory: what it would hear with, in the journal
        AiN07aAlike.dry(b, x, y, z, distance, tick, loud, hurt, error, min);
    }

}
