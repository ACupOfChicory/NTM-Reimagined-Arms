package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.water.LiquidEvents.Liquid;
import acup.gunfeel.water.WaterClass.Fuze;
import acup.gunfeel.water.WaterTickFlowTest.Bullet;
import acup.gunfeel.water.WaterTickFlowTest.Hit;
import acup.gunfeel.water.WaterTickFlowTest.P;

// The GL-54's grenades meet liquid as NTM's 40 mm ones do: an impact fuze that goes off on the surface, not a bullet
// the water stops and takes away.
class Gl54WaterTest {
    static LiquidPath.Fluids pool(Liquid liquid) {
        return new LiquidPath.Fluids() {
            @Override public LiquidPath.Cell at(int x, int y, int z) {
                return y < 64 ? new LiquidPath.Cell(liquid, 1F, false) : null;
            }

            @Override public Vec3d flow(int x, int y, int z) { return new Vec3d(0, 0, 0); }
        };
    }

    // one tick of the round of that ammo (4.7 blocks) from 1 block over the liquid, down at the angle: the hit NTM gets,
    // or null for none (the round goes on, skips or is gone)
    static Hit tick(String ammo, float threshold, float piercing, Liquid liquid, double degrees) {
        WaterTickFlowTest w = new WaterTickFlowTest();
        Bullet bullet = new Bullet();
        bullet.cls = WaterClass.of(ammo, false, 1, threshold, piercing, 4.7F, true);
        w.common("level", pool(liquid), Fuze.of(ammo));
        w.answer("miss", a -> ((Hit) a[0]).miss());
        w.answer("location", a -> ((Hit) a[0]).at());
        w.answer("blockHit", a -> new Hit(new P((double) a[0], (double) a[1], (double) a[2]), (int) a[3], false));
        double a = Math.toRadians(degrees);
        // from where the surface is 2 blocks of path away
        P from = new P(0.5, 64 + 2 * Math.sin(a), 0.5), to = new P(0.5 + 4.7 * Math.cos(a), from.y() - 4.7 * Math.sin(a), 0.5);
        WaterTickBase.pathOf(bullet, "level", from, to, w.b, w.ws);
        Hit got = (Hit) WaterTickBase.blocksOf(bullet, new Hit(to, 1, true), w.b, w.ws);
        return got.miss() ? null : got;
    }

    @Test
    void everyKindGoesOffOnTheSurfaceAsA40mmGrenadeDoes() {
        for (GrenadeKind kind : GrenadeKind.values()) for (Liquid liquid : new Liquid[] {Liquid.WATER, Liquid.LAVA}) {
            for (double degrees : new double[] {5, 8, 12, 25, 45, 90}) {
                String at = kind + " into " + liquid + " at " + degrees;
                // the AP kind's armour piercing is on its config
                boolean ap = kind == GrenadeKind.AP;
                Hit got = tick(kind.waterAmmo(), ap ? 10F : 0F, ap ? 0.15F : 0F, liquid, degrees);
                assertEquals(tick("ammo_standard_g40_he", 0F, 0F, liquid, degrees), got, at);
                if (degrees < 12) continue; // flatter than the fuze's 10°: it skips
                assertNotNull(got, at + ": gone without a blast");
                assertEquals(64.0, got.at().y(), 1e-9, at);
            }
        }
    }

    @Test
    void itIsAGrenadeWithAnImpactFuzeAndOnlyTheIncendiarySetsAlight() {
        for (GrenadeKind kind : GrenadeKind.values()) {
            String ammo = kind.waterAmmo();
            assertEquals(WaterClass.GRENADE, WaterClass.of(ammo, false, 1, 0F, 0F, 4.7F, true), kind.key);
            assertEquals(Fuze.IMPACT, Fuze.of(ammo), kind.key);
            assertEquals(kind == GrenadeKind.INCENDIARY, WaterClass.incendiary(ammo), kind.key);
            assertNull(WaterClass.Expansion.of(ammo), kind.key);
        }
    }
}
