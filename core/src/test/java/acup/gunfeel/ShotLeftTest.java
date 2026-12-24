package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.Materials.Material;
import acup.gunfeel.Materials.Source;
import acup.gunfeel.Materials.Verdict;
import acup.gunfeel.ammo.DuplexRule;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.CapNow;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.GunBalance;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.Hurts;
import acup.gunfeel.water.WaterTickBase;

/**
 * From what is left of a shot to the health it takes: a shot fired through the gun table, its damage lowered on the way
 * as the game lowers it (a pane by Materials, water by WaterTick, a body by NTM's rule), then the hit's whole way through
 * BalanceArmor and the pools. The game alone is a fake.
 */
class ShotLeftTest {
    private static final float EPS = 2e-5F;
    private static final String[] SETS = {null, "steel", "t51", "hev", "bj", "rpa"};
    private static final Verdict PANE = new Verdict(Material.GLASS, 1F, Source.RULE, "");
    // what is left in water where the bullet has 0.3 of its speed
    private static final float WATER = WaterTickBase.damageMult(1, 0.3);

    private ServerSettings.Snapshot remote;

    @BeforeEach
    void theJarsTables() {
        remote = ServerSettings.remote();
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(), Map.of(), ""));
    }

    // the guns of this test out of the gun table's caches too: other tests count what is in them
    @AfterEach
    void back() throws ReflectiveOperationException {
        ServerSettings.useRemote(remote);
        for (String cache : List.of("SHOTS", "FROM", "EXTRA", "UNDER")) {
            var field = BalanceGunsBase.class.getDeclaredField(cache);
            field.setAccessible(true);
            ((Map<?, ?>) field.get(null)).clear();
        }
    }

    /** a bullet or a beam: its damage now (NTM's field) */
    private static final class Shot {
        float damage;
    }

    private record Hurt(Object direct, String cat, boolean blast) {
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, InvocationHandler calls) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> calls.invoke(p, m, a);
        });
    }

    /** one gun with one round in one pair of hands, and whom it hits */
    private static final class Game {
        final Object gun = new Object(), ammo = new Object(), shooterEntity = new Object();
        final String gunName, ammoName;
        final Body shooter = body(true);
        boolean head, vnt, ir;
        float ratio = 1F;

        Game(String gun, String ammo) {
            gunName = gun;
            ammoName = ammo;
        }

        static Body body(boolean player) {
            return fake(Body.class, (p, m, a) -> switch (m.getName()) {
                case "player" -> player;
                case "maxHealth" -> 20F;
                default -> throw new AssertionError(m.getName());
            });
        }

        final FinalShots shots = fake(FinalShots.class, (p, m, a) -> switch (m.getName()) {
            case "client", "logOn", "explosion", "bulletBlast" -> false;
            case "gunsOn", "balanceOn" -> true;
            case "vnt" -> vnt;
            case "irConfig" -> ir;
            case "gunOf" -> gun();
            case "gunName" -> gunName();
            case "ammoName" -> a[0] instanceof String s ? s : ammoName();
            case "as" -> ratio;
            case "loadedAmmo" -> null;
            case "time" -> 100L;
            case "raw" -> a[0] == shooter() ? shooterEntity() : a[0];
            case "direct" -> ((Hurt) a[0]).direct();
            case "entity" -> shooterEntity();
            case "entityId" -> 7;
            case "category" -> ((Hurt) a[0]).cat();
            case "mobShooter" -> false;
            case "distance" -> 10.0;
            case "headCap" -> 0.8F;
            case "countShot" -> null;
            case "bulletNow", "struckNow" -> null;
            case "shotDamage" -> a[0] instanceof Shot s ? s.damage : Float.NaN;
            default -> throw new AssertionError(m.getName());
        });
        final HurtNow now = fake(HurtNow.class, (p, m, a) -> switch (m.getName()) {
            case "corrosion" -> 0F;
            case "onHead" -> head;
            case "headMultiplier" -> 1.75F;
            default -> throw new AssertionError(m.getName());
        });
        final Hurts hurts = fake(Hurts.class, (p, m, a) -> switch (m.getName()) {
            case "is" -> false;
            case "directKind" -> 0;
            case "ntmCategory" -> ((Hurt) a[0]).cat();
            case "typeName" -> "hbm:physical";
            default -> throw new AssertionError(m.getName());
        });
        final CapNow cap = fake(CapNow.class, (p, m, a) -> switch (m.getName()) {
            case "client" -> false;
            case "entity" -> a[0];
            default -> throw new AssertionError(m.getName());
        });

        private Object gun() { return gun; }
        private Object shooterEntity() { return shooterEntity; }
        private Body shooter() { return shooter; }
        private String gunName() { return gunName; }
        private String ammoName() { return ammoName; }

        /** the shot leaves the gun as a bullet's constructor has it: through the gun table and the scheme's pair */
        Shot fire(float ntm) {
            Shot s = new Shot();
            s.damage = BalanceGunsBase.shot(s, shooter, ammo, ntm, fake(GunBalance.class, (p, m, a) -> switch (m.getName()) {
                case "mainHand" -> gun;
                case "item" -> a[0];
                case "isGun" -> a[0] == gun;
                case "itemId", "stackId" -> a[0];
                case "namespace" -> "hbm";
                case "path" -> a[0] == gun ? "gun_" + gunName : "ammo_" + ammoName;
                case "freshStack", "ammoItem", "ammoStack" -> a[0];
                case "empty" -> false;
                case "walk" -> null;
                case "damageMult" -> 1F;
                case "min", "max" -> 1;
                case "fired" -> {
                    BalanceFinalBase.fired(a[0], shooter, a[2], a[3], shots, () -> true);
                    yield null;
                }
                case "warnPair" -> throw new AssertionError((Throwable) a[2]);
                default -> throw new AssertionError(m.getName());
            }));
            return s;
        }

        private BiFunction<Body, Integer, String> worn(String set) {
            return (b, slot) -> set;
        }

        /** the health a hit takes, NTM's own number NaN: a hit the scheme leaves to NTM shows */
        float hp(Body target, String set, Hurt hurt, float amount) {
            var reads = wearing(set);
            return BalanceArmorBase.applyOf(target, hurt, amount, 0F, 0F, Float.NaN, hurts, reads, now, cap, () -> true, worn(set));
        }

        float hp(Body target, String set, Shot s) {
            return hp(target, set, new Hurt(s, "PHYS", false), s.damage);
        }

        float drain(String set, Shot s) {
            return BalanceFinalBase.drain(body(true), new Hurt(s, "PHYS", false), wearing(set), () -> true, now);
        }

        private FinalShots wearing(String set) {
            return fake(FinalShots.class, (p, m, a) -> m.getName().equals("worn") ? set : m.invoke(shots, a));
        }
    }

    private static float pane(float damage) {
        return new Materials.Penetration().left(PANE, 1, damage, 0F, 0F);
    }

    /** what each way leaves of the damage, 0..1 */
    private static float[] ways(float damage) {
        return new float[] {1F, pane(damage) / damage, WATER, pane(damage) / damage * WATER};
    }

    @Test
    void aBulletTakesWhatIsLeftOfItOffEveryone() {
        for (String[] pair : new String[][] {{"g3", "r556_fmj"}, {"uzi", "p9_fmj"}, {"carbine", "r762_ap"}, {"m2", "bmg50_ap"}}) {
            Game g = new Game(pair[0], pair[1]);
            assertTrue(BalanceFinalBase.pairs().containsKey(pair[0] + "." + pair[1]), pair[0] + "." + pair[1]);
            for (String set : SETS) for (boolean player : new boolean[] {true, false}) {
                // a mob with nothing of the table on is NTM's, whose number has the loss in it
                if (set == null && !player) {
                    assertTrue(Float.isNaN(g.hp(Game.body(false), null, g.fire(10F))));
                    continue;
                }
                float whole = g.hp(Game.body(player), set, g.fire(10F));
                assertTrue(whole > 0F, set);
                for (float k : ways(g.fire(10F).damage)) {
                    Shot s = g.fire(10F);
                    s.damage *= k;
                    assertTrue(k > 0F && k <= 1F);
                    assertEquals(whole * k, g.hp(Game.body(player), set, s), whole * EPS, pair[0] + " on " + set + ", " + k + " left");
                }
            }
        }
    }

    @Test
    void theBodyBehindTakesLess() {
        // NTM: an express round goes through and loses half the health it took
        Game g = new Game("heavy_revolver", "m44_express");
        for (String set : SETS) {
            Shot s = g.fire(22.5F);
            float start = s.damage, first = g.hp(Game.body(true), set, s);
            s.damage -= first * 0.5F;
            float second = g.hp(Game.body(true), set, s);
            assertEquals(first * (start - first * 0.5F) / start, second, first * EPS);
            assertTrue(second < first, set);
        }
    }

    @Test
    void nothingMoreThanAWholeShot() {
        Game g = new Game("g3", "r556_fmj");
        Shot s = g.fire(10F);
        float whole = g.hp(Game.body(true), "hev", s);
        s.damage *= 3F;
        assertEquals(whole, g.hp(Game.body(true), "hev", s), 0F);
        // a pair's hit whose shot was not seen leaving the gun is a whole one
        Shot unseen = new Shot();
        unseen.damage = 0.1F;
        BalanceFinalBase.fired(unseen, g.shooter, g.gun, g.ammo, g.shots, () -> true);
        assertEquals(whole, g.hp(Game.body(true), "hev", unseen), 0F);
    }

    @Test
    void thePoolIsTakenByTheSameShare() {
        Game g = new Game("g3", "r556_fmj");
        for (String set : List.of("dns", "fau", "euphemium", "hev")) for (boolean head : new boolean[] {false, true}) {
            g.head = head;
            float whole = g.drain(set, g.fire(10F));
            Shot s = g.fire(10F);
            s.damage *= WATER;
            assertEquals(whole * WATER, g.drain(set, s), whole * EPS, set);
        }
    }

    @Test
    void eachPelletByItsOwnWay() {
        Game g = new Game("spas12", "g12");
        double pellets = BalanceFinalBase.pairs().get("spas12.g12").projectiles();
        assertEquals(8, pellets);
        float one = g.hp(Game.body(true), "steel", g.fire(4F)), all = 0F;
        float k = pane(g.fire(4F).damage) / g.fire(4F).damage;
        for (int i = 0; i < 8; i++) {
            Shot s = g.fire(4F);
            if (i % 2 == 0) s.damage *= k;
            all += g.hp(Game.body(true), "steel", s);
        }
        assertEquals(one * (4 + 4 * k), all, one * 8 * EPS);
    }

    @Test
    void aBeamByWhatItHasWhereItHits() {
        // the version sets the beam's damage for the one hit and gives it its own back
        Game g = new Game("lasrifle", "capacitor");
        assertTrue(BalanceFinalBase.pairs().containsKey("lasrifle.capacitor"));
        Shot beam = g.fire(20F);
        float own = beam.damage, whole = g.hp(Game.body(true), "bj", new Hurt(beam, "EN", false), own);
        beam.damage = own * 0.4F;
        assertEquals(whole * 0.4F, g.hp(Game.body(true), "bj", new Hurt(beam, "EN", false), beam.damage), whole * EPS);
        beam.damage = own;
        assertEquals(whole, g.hp(Game.body(true), "bj", new Hurt(beam, "EN", false), own), 0F);
    }

    @Test
    void aShotsPartsKeepItsLoss() {
        // the Tesla Cannon's arc names no projectile; its infrared arcs and the Shredder's plasma are made at the hit
        Game g = new Game("tesla_cannon", "capacitor_ir");
        Shot beam = g.fire(28F);
        g.vnt = true;
        Hurt arc = new Hurt(null, "EN", false);
        float whole = g.hp(Game.body(true), "bj", arc, beam.damage);
        beam.damage *= 0.5F;
        assertEquals(whole * 0.5F, g.hp(Game.body(true), "bj", arc, beam.damage), whole * EPS);
        g.vnt = false;
        g.ir = true;
        Shot sub = new Shot();
        sub.damage = beam.damage * 0.7F; // its own round's share, no loss
        BalanceFinalBase.beamSub(sub, g.shooter, new Object(), g.shots, () -> true);
        beam.damage *= 2F; // the version gives the beam its own back after the hit
        float ir = g.hp(Game.body(true), "bj", new Hurt(sub, "EN", false), sub.damage);
        assertEquals(whole * 0.5F, ir, whole * EPS);

        Game shredder = new Game("autoshotgun_shredder", "g12");
        Shot shell = shredder.fire(50F), clean = new Shot(), late = new Shot();
        clean.damage = shell.damage * 0.125F;
        BalanceFinalBase.submunition(clean, shredder.shooter, shredder.shots, () -> true);
        float full = shredder.hp(Game.body(true), "cmb", clean);
        shell.damage *= 0.6F;
        late.damage = shell.damage * 0.125F;
        BalanceFinalBase.submunition(late, shredder.shooter, shredder.shots, () -> true);
        assertEquals(full * 0.6F, shredder.hp(Game.body(true), "cmb", late), full * EPS);
        late.damage *= 0.5F; // and what the plasma itself loses after
        assertEquals(full * 0.3F, shredder.hp(Game.body(true), "cmb", late), full * EPS);
    }

    @Test
    void aHitsOwnWeightIsNotALoss() {
        // Duplex: the bullet's damage takes its share at its hit (again when it met something before), the scheme's is share()
        Game g = new Game("g3", "r556_duplex");
        g.ratio = 0.8F;
        Shot sp = new Game("g3", "r556_sp").fire(10F);
        float whole = g.hp(Game.body(true), "hev", sp);
        for (float k : new float[] {1F, 0.73F}) {
            Shot s = g.fire(10F);
            s.damage *= k;
            for (int hits = 0; hits < 2; hits++) {
                s.damage *= BalanceFinalBase.shareOf(s, g.shooter, "r556_duplex", "r556_sp", DuplexRule.SHARE, g.shots, () -> true);
                assertEquals(whole * DuplexRule.SHARE * k, g.hp(Game.body(true), "hev", s), whole * EPS, "duplex, " + k + " left");
            }
        }
        // the shock shell on one shocked already: a share of the gun's slug
        Game shock = new Game("spas12", "g12_shock");
        shock.ratio = 7F;
        Shot slug = new Game("spas12", "g12_slug").fire(30F);
        float slugHp = shock.hp(Game.body(true), "steel", slug);
        for (float k : new float[] {1F, 0.5F}) {
            Shot s = shock.fire(4F);
            s.damage *= k;
            s.damage *= BalanceFinalBase.hitAs(s, shock.shooter, "g12_shock", "g12_slug", 0.6F, shock.shots, () -> true);
            assertEquals(slugHp * 0.6F * k, shock.hp(Game.body(true), "steel", s), slugHp * EPS, "shock, " + k + " left");
        }
    }
}
