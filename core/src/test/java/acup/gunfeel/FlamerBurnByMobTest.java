package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.CapNow;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.Hurts;

/**
 * A flamethrower's burning a mob or a bot put on: dealt as FlamerHits.burn deals it (no projectile, the shooter its
 * cause), through BalanceArmor and then vanilla's armour as BalanceKit.vanillaBack has it. The set's armour is met once.
 */
class FlamerBurnByMobTest {
    private static final String[] SETS = {"steel", "t51", "hev", "bj", "rpa"};

    private ServerSettings.Snapshot remote;

    @BeforeEach
    void theJarsTables() {
        remote = ServerSettings.remote();
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(), Map.of(), ""));
    }

    @AfterEach
    void back() {
        ServerSettings.useRemote(remote);
    }

    /** a hurt: its projectile (null: a burning's), NTM's type and category, whether a mob is its cause */
    private record Hurt(Object direct, String type, String cat, boolean mob) {
    }

    @SuppressWarnings("unchecked")
    private static <T> T fake(Class<T> type, InvocationHandler calls) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> calls.invoke(p, m, a);
        });
    }

    private static final Body PLAYER = fake(Body.class, (p, m, a) -> switch (m.getName()) {
        case "player" -> true;
        case "maxHealth" -> 20F;
        default -> throw new AssertionError(m.getName());
    });
    private static final Body MOB = fake(Body.class, (p, m, a) -> switch (m.getName()) {
        case "player" -> false;
        case "maxHealth" -> 20F;
        default -> throw new AssertionError(m.getName());
    });
    private static final Hurts HURTS = fake(Hurts.class, (p, m, a) -> switch (m.getName()) {
        case "is" -> false;
        case "directKind" -> 0;
        case "ntmCategory" -> ((Hurt) a[0]).cat();
        case "typeName" -> ((Hurt) a[0]).type();
        default -> throw new AssertionError(m.getName());
    });
    private static final HurtNow NOW = fake(HurtNow.class, (p, m, a) -> switch (m.getName()) {
        case "corrosion" -> 0F;
        case "onHead" -> false;
        default -> throw new AssertionError(m.getName());
    });
    private static final CapNow CAP = fake(CapNow.class, (p, m, a) -> switch (m.getName()) {
        case "client" -> false;
        case "entity" -> a[0];
        default -> throw new AssertionError(m.getName());
    });

    private static FinalShots shots(String set) {
        return fake(FinalShots.class, (p, m, a) -> switch (m.getName()) {
            case "client", "vnt", "logOn" -> false;
            case "balanceOn" -> true;
            case "raw" -> a[0];
            case "worn" -> set;
            case "direct" -> ((Hurt) a[0]).direct();
            case "category" -> BalanceArmorBase.categoryOf(HURTS, a[0]);
            case "mobShooter" -> ((Hurt) a[0]).mob();
            case "radResistance" -> 0.0;
            default -> throw new AssertionError(m.getName());
        });
    }

    /** the health a hurt takes off a player in {@code set}: the balance's armour, then vanilla's 20 points if given back */
    private static float health(String set, Hurt hurt, float amount, float ntm) {
        var reads = shots(set);
        float left = BalanceArmorBase.applyOf(PLAYER, hurt, amount, 0F, 0F, ntm, HURTS, reads, NOW, CAP, () -> true, (b, slot) -> set);
        // BalanceKit.vanillaBack: the combat set's own points only for a hurt that is not the balance's
        boolean balance = BalanceArmorBase.categoryOf(HURTS, hurt) != null && !BalanceFinalBase.ntmShot(null, hurt, reads, () -> true);
        return balance ? left : left * (1 - Math.max(20 - left / 2, 4F) / 25);
    }

    private static Hurt burning(boolean mob) {
        return new Hurt(null, "hbm:fire", "FIRE", mob);
    }

    @Test
    void theArmourIsMetOnceWhoeverLitIt() {
        for (String fuel : FlamerRule.AMMO) for (String gun : FlamerRule.GUNS.keySet()) for (String set : SETS) {
            String pair = gun + "." + fuel;
            double[] burn = BalanceFinalBase.flamerBurnOf(PLAYER, pair, shots(set), () -> true, NOW);
            assertNotNull(burn, pair);
            FlamerScheme.hit(PLAYER, pair, 7, burn[0], (int) burn[1], 0);
            double hp = 0;
            for (long t = 1; t <= FlamerScheme.BATCH; t++) {
                var hurt = FlamerScheme.tick(PLAYER, true, true, true, 20, t);
                if (hurt != null) hp += hurt.hp();
            }
            FlamerScheme.forget(PLAYER);
            float amount = (float) hp;
            assertEquals(burn[0] * FlamerScheme.BATCH, hp, 1e-9, pair + " on " + set);
            for (boolean mob : new boolean[] {false, true})
                assertEquals(amount, FlamerScheme.burnNow(PLAYER, () -> health(set, burning(mob), amount, Float.NaN)), 1e-6F, pair + " on " + set + (mob ? " by a mob" : " by a player"));
        }
    }

    @Test
    void aMobsOwnShotStaysNtms() {
        // a mob's bullet of no pair: NTM's number, then vanilla's armour
        Hurt bullet = new Hurt(new Object(), "hbm:physical", "PHYS", true);
        float ntm = 3F, left = ntm * (1 - (20 - ntm / 2) / 25);
        assertEquals(left, health("steel", bullet, 5F, ntm), 1e-6F);
        // fire of a mob's that no flamethrower of the table lit is not the balance's either
        assertEquals(left, health("steel", burning(true), 5F, ntm), 1e-6F);
    }

    @Test
    void behindTheDoorAMobInASetIsNtms() {
        String pair = FlamerRule.GUNS.keySet().iterator().next() + "." + FlamerRule.AMMO[0];
        try {
            for (boolean door : new boolean[] {false, true}) for (String balance : new String[] {"arms", "ntm"}) {
                ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of("balance", balance), Map.of(), ""));
                HurtDoorBase.open(door ? () -> balance.equals("arms") : null);
                boolean ntms = door && balance.equals("arms");
                String at = "door " + door + ", balance " + balance;
                assertEquals(ntms, HurtDoorBase.on(), at);
                var s = BalanceFinalBase.state();
                assertEquals(ntms, BalanceFinalBase.armorOfWorn(MOB, s, () -> true, (b, slot) -> "t51") == null, at);
                assertNotNull(BalanceFinalBase.armorOfWorn(PLAYER, s, () -> true, (b, slot) -> "t51"), at);
                // no burning of the table's on it, neither a stream's nor a puddle's: NTM's own is not left out
                assertEquals(ntms, BalanceFinalBase.flamerBurnOf(MOB, pair, shots("t51"), () -> true, NOW) == null, at);
                FlamerScheme.stand(MOB, pair, 7, BalanceFinalBase.flamerStanding(MOB, pair, 7, shots("t51"), () -> true, NOW), 60, 0);
                assertEquals(!ntms, FlamerScheme.ours(MOB, () -> true), at);
                FlamerScheme.forget(MOB);
            }
        } finally {
            HurtDoorBase.open(null);
        }
    }
}
