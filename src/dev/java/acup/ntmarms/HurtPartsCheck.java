package acup.ntmarms;

import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeFuzeItem.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.GrenadeUniversalItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// The one door by the parts of the body, on a server (after BlastCheck, on HurtTableCheck's stand): the target has the pose a
// player's client would have sent. Without one there is a head by the height alone, no arm and no leg, and a blast takes the
// body whole, which is all the other parts of the stand can see.
final class HurtPartsCheck {
    private HurtPartsCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static List<Runnable> steps;
    // what the scene before has taken: the measure of those after it
    private static double measure;

    /** a point of the body to shoot at, blocks aside of its middle and above its feet */
    private record Spot(String name, HurtNumbers.Part part, double aside, double up) {
    }

    // the body first: the others are measured by it
    private static final List<Spot> SPOTS = List.of(
            new Spot("body", HurtNumbers.Part.BODY, 0, 1.1),
            new Spot("head", HurtNumbers.Part.HEAD, 0, 1.75),
            new Spot("right arm", HurtNumbers.Part.ARMS, .375, 1.1),
            new Spot("left arm", HurtNumbers.Part.ARMS, -.375, 1.1),
            new Spot("right leg", HurtNumbers.Part.LEGS, .125, .35),
            new Spot("left leg", HurtNumbers.Part.LEGS, -.125, .35));

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static void near(String what, double want, double got, String why) {
        boolean ok = got > 0 && Math.abs(want - got) <= 0.02 * want + 0.005;
        check(what, ok, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got) + (ok ? "" : why));
    }

    /** how many failed; the lines go beside {@code table} */
    static int write(String table) throws java.io.IOException {
        Files.write(Path.of(table).resolveSibling("parts.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.forEach(System.out::println);
        return fails;
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }

    private static double lost() {
        return 100 - HurtTableCheck.target.getHealth();
    }

    /** a player standing, their parts in blocks from the feet: as their client draws them */
    private static void pose() {
        var target = HurtTableCheck.target;
        ModelHits.put(HurtTableCheck.level, target, target.yBodyRot, List.of(
                new ModelBox("head", -.25, 1.5, -.25, .5, 0, 0, 0, .5, 0, 0, 0, .5),
                new ModelBox("body", -.25, .75, -.125, .5, 0, 0, 0, .75, 0, 0, 0, .25),
                new ModelBox("right_arm", -.5, .75, -.125, .25, 0, 0, 0, .75, 0, 0, 0, .25),
                new ModelBox("left_arm", .25, .75, -.125, .25, 0, 0, 0, .75, 0, 0, 0, .25),
                new ModelBox("right_leg", -.25, 0, -.125, .25, 0, 0, 0, .75, 0, 0, 0, .25),
                new ModelBox("left_leg", 0, 0, -.125, .25, 0, 0, 0, .75, 0, 0, 0, .25)));
    }

    private static void begin(HurtTableCheck.Kit kit, boolean posed) {
        SuitCheck.wear(HurtTableCheck.target, kit, true);
        SuitCheck.fresh(kit);
        HurtTableCheck.target.setYBodyRot(180F);
        ModelHits.clear(HurtTableCheck.level);
        if (posed) pose();
        if (ModelHits.hasPose(HurtTableCheck.target) != posed) check(kit.name() + ": the pose", false, posed ? "not taken" : "still there");
    }

    /** the gunner, in his place, looks at the spot */
    private static void aim(Spot at) {
        var gunner = HurtTableCheck.gunner;
        var target = HurtTableCheck.target;
        double x = target.getX() + at.aside() - gunner.getX(), z = target.getZ() - .125 - gunner.getZ();
        double down = gunner.getEyeY() - target.getY() - at.up();
        float yaw = (float) -Math.toDegrees(Math.atan2(x, z));
        gunner.setYRot(yaw);
        gunner.setYHeadRot(yaw);
        gunner.setXRot((float) Math.toDegrees(Math.atan2(down, Math.sqrt(x * x + z * z))));
    }

    // what the last shot left the barrel with, for a row that failed
    private static String line = "";

    /** where the bullets of a shot are and where they go, from the target; what the eyes' own line meets of its body */
    private static String line() {
        var gunner = HurtTableCheck.gunner;
        var target = HurtTableCheck.target;
        var eye = gunner.getEyePosition();
        var out = new StringBuilder("; the eyes' line meets ").append(ModelHits.clip(target, eye, eye.add(gunner.getLookAngle().scale(4)), target.getBoundingBox())
                .map(p -> p.subtract(target.position()).toString()).orElse("nothing")).append(", hp ").append(target.getHealth());
        for (var e : HurtTableCheck.level.getEntities(gunner, gunner.getBoundingBox().inflate(6)))
            if (e != target) out.append("; ").append(e.getType()).append(" at ").append(e.position().subtract(target.position())).append(" flies ").append(e.getDeltaMovement())
                    .append(" and meets ").append(ModelHits.clip(target, e.position(), e.position().add(e.getDeltaMovement().normalize().scale(4)), target.getBoundingBox())
                            .map(p -> p.subtract(target.position()).toString()).orElse("nothing"));
        // the body as a shot along z finds it, by hundredths of a block to a side; and its boxes in the world
        out.append("; pose ").append(ModelHits.hasPose(target)).append(", body ").append(target.yBodyRot).append(", hit at x");
        for (int i = -60; i <= 60; i += 5) {
            var from = target.position().add(i / 100D, 1.1, -2);
            if (ModelHits.clip(target, from, from.add(0, 0, 4), target.getBoundingBox()).isPresent()) out.append(' ').append(i);
        }
        for (var b : ModelHits.worldBoxes(target)) out.append("; ").append(b.part()).append(' ').append(b.x() - target.getX()).append(' ').append(b.y() - target.getY())
                .append(' ').append(b.z() - target.getZ()).append(" by ").append(b.ux()).append(' ').append(b.vy()).append(' ').append(b.wz());
        return out.toString();
    }

    private static void shots(String kitName, HurtTableCheck.Gun gun) {
        var kit = HurtTableCheck.kit(kitName);
        for (Spot at : SPOTS) {
            String name = gun.name() + " at " + kitName + ", " + at.name();
            steps.add(() -> {
                begin(kit, true);
                aim(at);
                HurtTableCheck.shoot(gun);
                line = line();
            });
            rest(4);
            steps.add(() -> {
                double got = lost();
                if (at.part() == HurtNumbers.Part.BODY) {
                    measure = got;
                    // a hit the cap has cut tells nothing of its part
                    check(name, got > 0 && got * HurtNumbers.get().part(HurtNumbers.Part.HEAD) < 17, String.format(Locale.ROOT, "%.3f", got));
                } else near(name, measure * HurtNumbers.get().part(at.part()), got, line);
            });
            rest(25);
        }
    }

    /** one shot at the spot; the health it takes lies between the two: whether the cap holds it */
    private static void takes(String kitName, HurtTableCheck.Gun gun, Spot at, double least, double most) {
        steps.add(() -> {
            begin(HurtTableCheck.kit(kitName), true);
            aim(at);
            HurtTableCheck.shoot(gun, stack -> {
                if (!gun.name().startsWith("folly.")) return;
                // it fires for a player who has aimed it for five seconds
                GunBaseNTItem.setIsAiming(stack, true);
                GunBaseNTItem.setLastAnim(stack, 0, com.hbm.render.anim.AnimationEnums.GunAnimation.SPINUP);
                GunBaseNTItem.setAnimTimer(stack, 0, 100);
            });
            line = line();
        });
        rest(4);
        steps.add(() -> {
            double got = lost();
            boolean ok = got >= least && got <= most;
            check(gun.name() + " at " + kitName + ", " + at.name() + (most > 17.05 ? ": no cap" : ": the cap"), ok, String.format(Locale.ROOT, "%.3f", got) + (ok ? "" : line));
        });
        rest(65);
    }

    /** one press at the body: the table's own HP under the cap as it is set now */
    private static void strong(String kitName, HurtTableCheck.Gun gun, Spot at) {
        steps.add(() -> {
            begin(HurtTableCheck.kit(kitName), true);
            aim(at);
            HurtTableCheck.rounds = gun.name().startsWith("double_barrel") ? 2 : 1;
            HurtTableCheck.shoot(gun);
            HurtTableCheck.rounds = 1;
            line = line();
        });
        rest(4);
        steps.add(() -> {
            HurtNumbers n = HurtNumbers.get();
            String[] of = gun.name().split("\\.");
            double whole = HurtRule.hurt(n, n.shot(of[0], of[1], null).hit(), 1, kitName.equals("bare") ? HurtNumbers.BARE : n.set(kitName, null), true, false, false, 1);
            double want = HurtDoorBase.capped(n, of[1], whole), got = lost();
            boolean ok = got >= want * 0.97 && got <= want * 1.03;
            check(String.format(Locale.ROOT, "%s at %s, %.1f of its own: %.2f by the cap", gun.name(), kitName, whole, want), ok, String.format(Locale.ROOT, "%.3f", got) + (ok ? "" : line));
        });
        rest(65);
    }

    // The same blast at the same place on a body with a pose and without: the balance's numbers are of the whole body's
    // distance, and no part counts for more in it
    private static void blast(String kitName, EnumGrenadeShell shell, EnumGrenadeFilling filling, double ahead, double up) {
        var kit = HurtTableCheck.kit(kitName);
        String name = String.format(Locale.ROOT, "%s %.1f before %s, %.1f up", filling.name().toLowerCase(Locale.ROOT), ahead, kitName, up);
        for (boolean posed : new boolean[] {false, true}) {
            steps.add(() -> {
                begin(kit, posed);
                var target = HurtTableCheck.target;
                var g = new GrenadeUniversalEntity(HurtTableCheck.level, HurtTableCheck.gunner, GrenadeUniversalItem.make(shell, filling, EnumGrenadeFuze.S3, null));
                // aside, out of the gunner's way
                g.setPos(target.getX() + ahead, target.getY() + up, target.getZ());
                g.explode();
            });
            rest(2);
            steps.add(() -> {
                if (posed) near(name + ", with a pose", measure, lost(), "");
                else {
                    measure = lost();
                    check(name + ", without", measure > 0, String.format(Locale.ROOT, "%.3f%s", measure, measure > 16.9 ? " (the cap)" : ""));
                }
            });
            rest(25);
        }
    }

    static void plan(List<Runnable> to) {
        steps = to;
        steps.add(() -> HurtTableCheck.keys(java.util.Map.of("balance", "arms")));
        var smg = new HurtTableCheck.Gun("greasegun.p9_fmj", ModItems.GUN_GREASEGUN::get, () -> XFactory9mm.p9_fmj);
        var laser = new HurtTableCheck.Gun("laser_pistol.capacitor", ModItems.GUN_LASER_PISTOL::get, () -> XFactoryEnergy.energy_las);
        var rifle = new HurtTableCheck.Gun("amat_subtlety.bmg50_sm", ModItems.GUN_AMAT_SUBTLETY::get, () -> XFactory50.bmg50_sm);
        // the server turns a player's body by itself, and one who stands keeps it up to 50 degrees off their look: a swing
        // brings it to the look, or the pose, given at the look, would stand turned
        steps.add(() -> {
            HurtTableCheck.begin(HurtTableCheck.kit("bare"));
            HurtTableCheck.target.attackAnim = 1F;
        });
        rest(40);
        steps.add(() -> HurtTableCheck.target.attackAnim = 0F);
        shots("bare", smg);
        shots("iron", smg);
        shots("t51", smg);
        shots("t51", laser);
        shots("dns", rifle);
        // the body has a cap, the head none; the silver bullet kills through any armour, by a leg too
        var silver = new HurtTableCheck.Gun("folly.secret_folly_sm", ModItems.GUN_FOLLY::get, () -> com.hbm.items.weapon.sedna.factory.XFactoryFolly.folly_sm);
        Spot body = SPOTS.get(0), head = SPOTS.get(1), leg = SPOTS.get(5);
        // the cap grows with the hit: some life left of a strong one, none of an overkill; two barrels are one press
        var classic = new HurtTableCheck.Gun("double_barrel.g10_slug", ModItems.GUN_DOUBLE_BARREL::get, () -> com.hbm.items.weapon.sedna.factory.XFactory10ga.g10_slug);
        var dragon = new HurtTableCheck.Gun("double_barrel_sacred_dragon.g10_slug", ModItems.GUN_DOUBLE_BARREL_SACRED_DRAGON::get, () -> com.hbm.items.weapon.sedna.factory.XFactory10ga.g10_slug);
        strong("bare", rifle, body);
        strong("t51", rifle, body);
        strong("t51", classic, body);
        strong("t51", dragon, body);
        steps.add(() -> HurtTableCheck.keys(java.util.Map.of("balance", "arms", "damageCap", "false")));
        strong("t51", classic, body);
        steps.add(() -> HurtTableCheck.keys(java.util.Map.of("balance", "arms")));
        takes("bare", rifle, head, 18, 100);
        for (String kit : new String[] {"bare", "t51", "dns"}) for (Spot at : new Spot[] {body, leg}) takes(kit, silver, at, 20, 100);
        var shaped = new HurtTableCheck.Gun("panzerschreck.rocket_heat", ModItems.GUN_PANZERSCHRECK::get,
                () -> java.util.Arrays.stream(com.hbm.items.weapon.sedna.factory.XFactoryRocket.rocket_rpzb).filter(c -> "rocket_heat".equals(BalanceFinal.ammoName(c))).findFirst().orElseThrow());
        takes("bare", shaped, body, 20, 100);
        takes("t51", shaped, body, 17.1, 24);
        for (String kit : new String[] {"bare", "t51"}) {
            for (double ahead : new double[] {.6, 1.5, 3}) blast(kit, EnumGrenadeShell.FRAG, EnumGrenadeFilling.HE, ahead, .1);
            blast(kit, EnumGrenadeShell.FRAG, EnumGrenadeFilling.HE, 1.5, 1.7);
            blast(kit, EnumGrenadeShell.FRAG, EnumGrenadeFilling.POWDER, 1.5, .1);
        }
        steps.add(() -> ModelHits.clear(HurtTableCheck.level));
    }
}
