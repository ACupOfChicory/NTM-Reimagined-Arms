package acup.ntmarms;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.CapNow;
import acup.ntmarms.host.FinalShots;
import acup.ntmarms.host.HurtNow;
import acup.ntmarms.host.Hurts;

/** The game around the scheme's hits as the tests of whole tables need it: a player, a mob, a hurt, a projectile. */
final class SchemeFakes {
    private SchemeFakes() {
    }

    /** a projectile: its damage now (NTM's field) */
    static final class Shot {
        float damage;

        Shot(float damage) {
            this.damage = damage;
        }
    }

    /** a hurt's source: what NTM's names, with no entity (a turret's, a burning's); {@code through}: NTM's armour lets it by */
    record Hurt(String type, String cat, boolean through) {
        // each source is its own, as the game's
        @Override public boolean equals(Object o) { return this == o; }
        @Override public int hashCode() { return System.identityHashCode(this); }
    }

    @SuppressWarnings("unchecked")
    static <T> T fake(Class<T> type, InvocationHandler calls) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> type.getSimpleName();
            default -> calls.invoke(p, m, a);
        });
    }

    static Body body(boolean player) {
        return fake(Body.class, (p, m, a) -> switch (m.getName()) {
            case "player" -> player;
            case "maxHealth" -> 20F;
            default -> throw new AssertionError(m.getName());
        });
    }

    static final Hurts HURTS = fake(Hurts.class, (p, m, a) -> switch (m.getName()) {
        case "is" -> (int) a[1] == Hurts.BYPASSES_EFFECTS && ((Hurt) a[0]).through();
        case "directKind" -> 0;
        case "ntmCategory" -> ((Hurt) a[0]).cat();
        case "typeName" -> ((Hurt) a[0]).type();
        default -> throw new AssertionError(m.getName());
    });

    static final HurtNow NOW = fake(HurtNow.class, (p, m, a) -> switch (m.getName()) {
        case "corrosion" -> 0F;
        case "onHead" -> false;
        case "floorOf" -> 1F;
        case "underOf", "floorExtra" -> null;
        case "ntmPierce" -> 0F;
        default -> throw new AssertionError(m.getName());
    });

    static final CapNow CAP = fake(CapNow.class, (p, m, a) -> switch (m.getName()) {
        case "client" -> false;
        case "entity" -> a[0];
        default -> throw new AssertionError(m.getName());
    });

    /** NTM's radiation protection of the whole sets of the tables */
    static final Map<String, Double> RAD = Map.of("none", 0.0, "steel", .045, "t51", 1.0, "hev", 2.3, "bj", 1.0, "rpa", 2.0, "fau", 4.0, "dns", 5.0);

    /** the game's reads of a body in {@code set} ("none": bare); a blast's bullet is the blast itself here */
    static FinalShots shots(String set) {
        return fake(FinalShots.class, (p, m, a) -> switch (m.getName()) {
            case "client", "vnt", "logOn", "mobShooter", "explosion" -> false;
            case "balanceOn" -> true;
            case "bulletBlast" -> BalanceArmorBase.bulletBlastNow();
            case "direct", "entity", "bulletNow", "struckNow", "currentImpact", "projectileOwner" -> null;
            case "raw", "boundBullet" -> a[0];
            case "worn" -> set.equals("none") ? null : set;
            case "category" -> BalanceArmorBase.categoryOf(HURTS, a[0]);
            case "radResistance" -> RAD.get(set);
            case "shotDamage" -> a[0] instanceof Shot s ? s.damage : Float.NaN;
            case "boxDistance" -> 0.0;
            case "blastSize" -> 5.0;
            default -> throw new AssertionError(m.getName());
        });
    }

    /** the health a hurt of {@code amount} takes off {@code body} in {@code set}; {@code ntm}: what NTM's armour leaves */
    static float health(Body body, String set, Hurt hurt, float amount, float ntm) {
        return BalanceArmorBase.applyOf(body, hurt, amount, 0F, 0F, ntm, HURTS, shots(set), NOW, CAP, BalanceFinalBase::on, (b, slot) -> set.equals("none") ? null : set);
    }

    /** the server's settings with the balance ours or NTM's */
    static void balance(boolean arms) {
        ServerSettings.useRemote(new ServerSettings.Snapshot("", Map.of(BalanceKeys.KEY, arms ? "arms" : "ntm"), Map.of(), ""));
    }

    /** a table of core/src/test/tables: its rows by the columns' names */
    static List<Map<String, String>> table(String name) {
        try {
            var lines = Files.readAllLines(Path.of("core/src/test/tables", name));
            String[] head = lines.getFirst().split("\t");
            List<Map<String, String>> out = new ArrayList<>();
            for (String l : lines.subList(1, lines.size())) {
                String[] c = l.split("\t");
                Map<String, String> row = new LinkedHashMap<>();
                for (int i = 0; i < head.length; i++) row.put(head[i], c[i]);
                out.add(row);
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
