package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiN05Alike.Branch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N05a: AiBots' line of fire kept clear of its own (friendInLine, past, beside, crosses) as it was
 * before core took it, word for word but the lines marked "alike:" (the branch counts of AiN05Alike, the level's mobs by
 * AiBotsBase.LEVELS, the flags and helpers by AiBots). Goes with the check, in the cleanup after it.
 */
final class AiBotsOld {
    private AiBotsOld() {
    }

    static boolean friendInLine(ServerLevel level, Mob shooter, Vec3 from, Vec3 to, double coneDegrees) {
        AiBotsBase.PerLevelBase<?> l = AiBotsBase.LEVELS.get(level); // alike: of(level)
        if (l == null) { AiN05Alike.hit(Branch.NO_LEVEL); return false; } // alike: hit
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1e-3) { AiN05Alike.hit(Branch.SHORT); return false; } // alike: hit
        Vec3 u = d.scale(1 / len), look = shooter.getViewVector(1F);
        // a shot goes on past where it is aimed (a place it fires at, a miss) until a block stops it: glass, a door, a
        // thin board it goes through (NTM's bullets pierce them), what stops bullets (protection 2 and up) or its reach
        // stops the line
        len = Math.max(len, past(level, from, u));
        Vec3 end = from.add(u.scale(len + 1));
        double tan = Math.tan(Math.toRadians(coneDegrees));
        // its bullets' speed: one of its own is kept clear where it will be when the bullet gets there (leadLine)
        AiBot sb = AiBots.leadLine ? AiBots.get(shooter) : null; // alike: AiBots.
        AiGunner lead = sb != null ? sb.gunner : null;
        if (lead == null) AiN05Alike.hit(Branch.LEAD_NULL); // alike: hit
        for (AiBotBase bb : l.bots.values()) { AiBot b = (AiBot) bb; // alike: PerLevelBase<?>
            Mob m = b.mob;
            if (m == shooter) { AiN05Alike.hit(Branch.SELF); continue; } // alike: hit
            if (m.isRemoved() || !m.isAlive()) { AiN05Alike.hit(Branch.GONE); continue; } // alike: hit
            if (!AiTeams.own(shooter, m)) { AiN05Alike.hit(Branch.NOT_OWN); continue; } // alike: hit
            if (crosses(m, from, u, end, len, tan, lead) || AiBots.wideLine && beside(m, from, look)) return true; // alike: AiBots.
        }
        if (shooter.getTeam() == null) AiN05Alike.hit(Branch.PLAYERS_NO_TEAM); // alike: hit
        if (shooter.getTeam() != null) for (Player p : level.players()) {
            if (p.isSpectator()) AiN05Alike.hit(Branch.PLAYER_SPECTATOR); // alike: hit
            if (!p.isSpectator() && p.isAlive() && AiTeams.own(shooter, p) && (crosses(p, from, u, end, len, tan, lead) || AiBots.wideLine && beside(p, from, look))) { AiN05Alike.hit(Branch.PLAYER_HIT); return true; } // alike: AiBots., hit
        }
        return false;
    }

    /** how far along u from `from` a bullet goes before a block stops it, PAST at most */
    static double past(ServerLevel level, Vec3 from, Vec3 u) {
        Vec3 far = from.add(u.scale(AiBots.PAST)); // alike: AiBots.
        double t = VoxelRay.blocked(AiBots.voxels(level), from.x, from.y, from.z, far.x, far.y, far.z, AiBots.STOPS); // alike: AiBots.
        AiN05Alike.hit(t < 0 ? Branch.PAST_FULL : Branch.PAST_BLOCKED); // alike: hit
        return t < 0 ? AiBots.PAST : t * AiBots.PAST; // alike: AiBots.
    }

    /** the near margin at t blocks along the line: NEAR_MARGIN out to NEAR_LINE, then (leadLine) less and less out to NEAR_FADE, not cut off at once */
    static double near(double t) {
        if (t < AiBots.NEAR_LINE) return AiBots.NEAR_MARGIN; // alike: AiBots.
        if (!AiBots.leadLine || t >= AiBots.NEAR_FADE) return 0; // alike: AiBots.
        AiN05Alike.hit(Branch.NEAR_FADING); // alike: hit
        return AiBots.NEAR_MARGIN * (AiBots.NEAR_FADE - t) / (AiBots.NEAR_FADE - AiBots.NEAR_LINE); // alike: AiBots.
    }

    // whether the entity stands close beside the shooter's eye, anywhere but right behind it (the stands: 0.5 to 1.3
    // blocks off, 40 to 125 degrees off the look, hit by the bullet's first tick)
    private static boolean beside(LivingEntity m, Vec3 from, Vec3 look) {
        Vec3 c = m.getBoundingBox().getCenter();
        double dx = c.x - from.x, dz = c.z - from.z, h = Math.hypot(dx, dz);
        if (h >= AiBots.BESIDE || Math.abs(c.y - from.y) > 2.5) return false; // alike: AiBots.
        double lh = Math.hypot(look.x, look.z);
        // closer than a block: hit whichever side of it
        if (h < 1 || lh < 1e-3) { AiN05Alike.hit(Branch.BESIDE_CLOSE); return true; } // alike: hit
        boolean r = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, (dx * look.x + dz * look.z) / (h * lh))))) < AiBots.BEHIND_DEGREES; // alike: AiBots., hit
        AiN05Alike.hit(r ? Branch.BESIDE_ANGLE : Branch.BESIDE_BEHIND); // alike: hit
        return r; // alike: hit
    }

    // whether the entity is in the cone from `from` along u (len long, widening by tan a block)
    private static boolean crosses(LivingEntity m, Vec3 from, Vec3 u, Vec3 end, double len, double tan, @Nullable AiGunner lead) {
        net.minecraft.world.phys.AABB box = m.getBoundingBox();
        // how far along the line it stands (behind the gun or past the line's end: not in it)
        double t = ((box.minX + box.maxX) / 2 - from.x) * u.x + ((box.minY + box.maxY) / 2 - from.y) * u.y + ((box.minZ + box.maxZ) / 2 - from.z) * u.z;
        if (t <= 0 || t > len + 1) { AiN05Alike.hit(t <= 0 ? Branch.BEHIND : Branch.PAST_END); return false; } // alike: hit
        if (lead != null) {
            // its last step, carried on for as long as the shot takes to leave and to get to it (a player's: as its
            // client moves it, its old place is not the last tick's)
            Vec3 known = m instanceof Player ? m.getKnownMovement() : null;
            if (known != null) AiN05Alike.hit(Branch.PLAYER_KNOWN); // alike: hit
            double dx = known != null ? known.x : m.getX() - m.xo, dy = known != null ? known.y : m.getY() - m.yo, dz = known != null ? known.z : m.getZ() - m.zo;
            double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (step <= 1e-4) AiN05Alike.hit(Branch.STEP_ZERO); // alike: hit
            if (step > 1e-4) {
                if (step > AiBots.LEAD_STEP) { // alike: AiBots.
                    AiN05Alike.hit(Branch.STEP_CLAMP); // alike: hit
                    dx *= AiBots.LEAD_STEP / step; // alike: AiBots.
                    dy *= AiBots.LEAD_STEP / step; // alike: AiBots.
                    dz *= AiBots.LEAD_STEP / step; // alike: AiBots.
                }
                double ticks = AiBots.LEAD_FIRE + t / lead.leadSpeed(m.level().getGameTime()); // alike: AiBots.
                box = box.expandTowards(dx * ticks, dy * ticks, dz * ticks);
            }
        }
        net.minecraft.world.phys.AABB grown = box.inflate(0.3 + t * tan + (AiBots.wideLine ? near(t) : 0)); // alike: AiBots.
        boolean in = grown.contains(from); // alike: hit
        boolean r = in || grown.clip(from, end).isPresent(); // alike: hit
        AiN05Alike.hit(in ? Branch.CONTAINS : r ? Branch.CLIP : Branch.MISS); // alike: hit
        return r; // alike: hit
    }
}
