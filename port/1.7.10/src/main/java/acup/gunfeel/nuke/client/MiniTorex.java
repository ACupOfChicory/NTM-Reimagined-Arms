package acup.gunfeel.nuke.client;

import java.util.Random;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.effect.EntityNukeTorex.Cloudlet;
import com.hbm.entity.effect.EntityNukeTorex.TorexType;

import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import acup.gunfeel.nuke.MiniNukeCloud;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * Client: a small nuclear blast's cloud a tick on, in place of NTM 1.7.10's own simulation (MixinMiniNukeTorex). That
 * one always runs a cloud of scale 1.5 and draws it scaled: a small blast's would be a bomb's, its shock ring 225 blocks
 * wide. This is the cloud the mod has on 26.2: NTM's newer simulation, every size by the scale, with the mod's ring (out
 * to three times the blast's radius, {@link MiniNukeCloud}), its smoke left lying behind it and its heat; without the
 * condensation rings of a bomb. NTM's renderer draws it, the puffs being {@link MiniPuff}s.
 */
public final class MiniTorex {
    private MiniTorex() {
    }

    /** the ground's height in a column */
    interface Ground {
        int at(int x, int z);
    }

    public static void tick(EntityNukeTorex t) {
        World level = t.worldObj;
        WorldView chunks = Worlds.of(level);
        int own = MathHelper.floor_double(t.posY);
        // the cloud's own height where the client has no chunk
        simulate(t, level.rand, (x, z) -> chunks.hasChunk(x >> 4, z >> 4) ? level.getHeightValue(x, z) : own);
        if (t.ticksExisted < 120 * t.getScale()) level.lastLightningBolt = 2;
    }

    static void simulate(EntityNukeTorex t, Random rand, Ground ground) {
        double s = t.getScale(), cs = 1.5;
        int age = t.ticksExisted, maxAge = t.getMaxAge();
        if (age == 1) {
            t.coreHeight = t.convectionHeight = t.torusWidth = 3 * s;
            t.rollerSize = s;
        }
        if (t.lastSpawnY == -1) t.lastSpawnY = t.posY - 3;
        int spawnTarget = Math.max(ground.at(MathHelper.floor_double(t.posX), MathHelper.floor_double(t.posZ)) - 3, 1);
        double moveSpeed = 0.5;
        if (Math.abs(spawnTarget - t.lastSpawnY) < moveSpeed) t.lastSpawnY = spawnTarget;
        else t.lastSpawnY += moveSpeed * Math.signum(spawnTarget - t.lastSpawnY);

        double range = (t.torusWidth - t.rollerSize) * 0.5, speed = speed(age, maxAge);
        int lifetime = Math.min(age * age + 200, maxAge - age + 200);
        int puffs = (int) (0.6 * Math.ceil(10 * speed * speed * Math.min(1, 1200 / (double) lifetime)));
        for (int i = 0; i < puffs; i++) {
            MiniPuff puff = new MiniPuff(t, rand, t.posX + rand.nextGaussian() * range, t.lastSpawnY, t.posZ + rand.nextGaussian() * range, turn(rand),
                    lifetime, TorexType.STANDARD);
            puff.setScale((float) (Math.sqrt(s) * 3 + age * 0.0025 * s), (float) (Math.sqrt(s) * 3 + age * 0.0025 * 6 * cs * s));
            t.cloudlets.add(puff);
        }

        int ring = MiniNukeCloud.shockTicks(s);
        if (age < ring) {
            for (int i = 0, n = Math.min(age * 2, MiniNukeCloud.shockPuffs(s)); i < n; i++) {
                MiniPuff puff = shock(t, rand, ground, age, MiniNukeCloud.shockLife());
                puff.setScale(MiniNukeCloud.shockWidth((float) s * 5F), MiniNukeCloud.shockHeight((float) s * 2F));
                puff.setMotion(MiniNukeCloud.shockMotion(s));
                t.cloudlets.add(puff);
            }
        }
        if (age < 200) {
            int life = (int) (lifetime * s);
            for (int i = 0; i < 2; i++) {
                MiniPuff puff = new MiniPuff(t, rand, t.posX, t.posY + t.coreHeight, t.posZ, turn(rand), life, TorexType.RING);
                puff.setScale((float) (Math.sqrt(s) * cs + age * 0.0015 * s), (float) (Math.sqrt(s) * cs + age * 0.0015 * 6 * cs * s));
                t.cloudlets.add(puff);
            }
        }

        t.cloudlets.removeIf(c -> c.isDead);
        for (Cloudlet c : t.cloudlets) if (c instanceof MiniPuff puff) puff.move(speed);

        t.coreHeight += 0.15;
        t.torusWidth += 0.05;
        t.rollerSize = t.torusWidth * 0.35;
        t.convectionHeight = t.coreHeight + t.rollerSize;

        // the smoke the ring leaves lying behind it: NTM's own shock puffs, still and long lived, while the ring goes on
        if (age < ring) {
            for (int i = 0, n = Math.min(age * 2, MiniNukeCloud.smokePuffs(s)); i < n; i++) {
                MiniPuff puff = shock(t, rand, ground, age, Math.max(400 - age * 20, 50));
                puff.setScale((float) s * 5F, (float) s * 2F);
                puff.setMotion(MathHelper.clamp_double(0.25 * age - 5, 0, 1));
                t.cloudlets.add(puff);
            }
        }
        t.heat = MiniNukeCloud.heat(s, age, maxAge);
    }

    // a puff on the ground where the ring is now
    private static MiniPuff shock(EntityNukeTorex t, Random rand, Ground ground, int age, int life) {
        double radius = (age + rand.nextDouble() * 2) * 1.5;
        float rot = turn(rand);
        double x = t.posX + radius * MathHelper.cos(rot), z = t.posZ - radius * MathHelper.sin(rot);
        return new MiniPuff(t, rand, x, ground.at((int) x + 1, (int) z), z, rot, life, TorexType.SHOCK);
    }

    private static float turn(Random rand) {
        return (float) (rand.nextDouble() * 2 * Math.PI);
    }

    /** how fast the cloud goes at an age: at full speed for a quarter of its life, then slower to a stop at its end */
    public static double speed(int age, int maxAge) {
        int slow = maxAge / 4;
        if (age > maxAge) return 0;
        return age > slow ? 1 - (age - slow) / (double) (maxAge - slow) : 1;
    }
}
