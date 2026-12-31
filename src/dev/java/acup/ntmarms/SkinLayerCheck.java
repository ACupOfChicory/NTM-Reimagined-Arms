package acup.ntmarms;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;

import com.hbm.entity.ModEntities;
import com.hbm.entity.mob.FBIEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.mojang.authlib.GameProfile;

import acup.ntmarms.ai.AiLeanBase;
import acup.ntmarms.ai.Stance;
import acup.ntmarms.guard.GuardSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The guard and the outer layer of a skin, on a dedicated server (the last part of TurretBlastCheck's run, both
 * versions): a player with a whole second layer and an agent with its hat are shot at, and the reports of the shooter's
 * client are made here, by the pose it would draw. An honest hit on the hat stays a head, on a sleeve or a trouser leg a
 * limb, on the jacket the body, none refused. Of a client that lies, a hit off the bullet's way is refused, and a chest
 * said to be the head is counted as the body.
 */
final class SkinLayerCheck {
    /** a player's model pixel, blocks; a shot's ticks */
    private static final double S = .9375 / 16;
    private static final int WARM = 40, REST = 30;
    private static final float DAMAGE = 30F;

    private enum Lie {
        NONE, ASIDE, HEAD
    }

    /** {@code x}, {@code y}: where on the model, blocks from its feet's middle */
    private record Shot(String what, boolean agent, double x, double y, byte zone, Lie lie) {
    }

    private static final List<Shot> SHOTS = List.of(
            new Shot("a player's forehead, on the hat", false, 0, 28.3 * S, ClientHitRules.HEAD, Lie.NONE),
            new Shot("the hat's edge past a player's head", false, 4.3 * S, 28 * S, ClientHitRules.HEAD, Lie.NONE),
            new Shot("a player's sleeve", false, 6 * S, 18 * S, ClientHitRules.LIMB, Lie.NONE),
            new Shot("a player's trouser leg", false, 2 * S, 6 * S, ClientHitRules.LIMB, Lie.NONE),
            new Shot("a player's jacket", false, 0, 18 * S, ClientHitRules.BODY, Lie.NONE),
            new Shot("an agent's forehead, on the hat", true, 0, 28.3 / 16, ClientHitRules.HEAD, Lie.NONE),
            new Shot("the hat's edge past an agent's head", true, 4.3 / 16, 28.0 / 16, ClientHitRules.HEAD, Lie.NONE),
            new Shot("an agent's leg", true, 2.0 / 16, 6.0 / 16, ClientHitRules.LIMB, Lie.NONE),
            new Shot("an agent's chest", true, 0, 18.0 / 16, ClientHitRules.BODY, Lie.NONE),
            new Shot("a lie: a player's chest, said to be the agent beside", false, 0, 18 * S, ClientHitRules.BODY, Lie.ASIDE),
            new Shot("a lie: an agent's chest, said to be the player beside", true, 0, 18.0 / 16, ClientHitRules.BODY, Lie.ASIDE),
            new Shot("a lie: a player's jacket, said to be the head", false, 0, 18 * S, ClientHitRules.BODY, Lie.HEAD),
            new Shot("a lie: an agent's chest, said to be the head", true, 0, 18.0 / 16, ClientHitRules.BODY, Lie.HEAD));

    private static ServerLevel level;
    private static FBIEntity agent;
    private static FakePlayer target, shooter;
    private static Vec3 at;
    private static int tick, shot = -1, bullet;
    private static long taken, refused;
    private static byte said;

    private SkinLayerCheck() {
    }

    /** a tick of it, on a level floor about {@code feet}; true: all is done */
    static boolean step(ServerLevel where, Vec3 feet, BiConsumer<Boolean, String> judge) {
        if (tick == 0) {
            level = where;
            at = feet;
            GuardSettings.fix(GuardSettings.DEFAULTS);
            agent = new FBIEntity(ModEntities.FBI.get(), level);
            agent.setNoAi(true);
            TurretBlastCheck.move(agent, at, 0, 0);
            agent.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10000);
            level.addFreshEntity(agent);
            target = player("skinTarget", at.add(3, 0, 0));
            shooter = player("skinShooter", at.add(1.5, 0, 9));
            ClientHitsBase.STAND_LOG.clear();
            ClientHitsBase.WHY.clear();
            ClientHitsBase.standLog = true;
        }
        stand(agent, at);
        stand(target, at.add(3, 0, 0));
        if (tick % ModelHits.INTERVAL == 0) {
            ModelHits.put(level, agent, 0, AiLeanBase.boxes(Stance.STAND, false, 0F, 0));
            ModelHits.receive(shooter, new ModelPosePayload(target.getId(), target.getUUID(), target.getX(), target.getY(), target.getZ(), 0, layered()));
        }
        if (tick++ < WARM || (tick - WARM) % REST != 1) return false;
        if (shot >= 0) result(SHOTS.get(shot), judge);
        if (++shot == SHOTS.size()) {
            ClientHitsBase.standLog = false;
            return true;
        }
        fire(SHOTS.get(shot));
        return false;
    }

    private static FakePlayer player(String name, Vec3 to) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name));
        p.setGameMode(GameType.SURVIVAL);
        TurretBlastCheck.move(p, to, 0, 0);
        level.addNewPlayer(p);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        //? if >=26 {
        p.connection.markClientLoaded();
        //?}
        return p;
    }

    private static void stand(LivingEntity e, Vec3 to) {
        TurretBlastCheck.move(e, to, 0, 0);
        e.setYBodyRot(0);
        e.setYHeadRot(0);
        e.setDeltaMovement(Vec3.ZERO);
        e.setHealth(e.getMaxHealth());
    }

    /** what a client draws of a player whose skin has the whole second layer */
    private static List<ModelBox> layered() {
        var out = new java.util.ArrayList<ModelBox>();
        part(out, "root/head", "hat", 0, 28, 8, 8, 8, .5);
        part(out, "root/body", "jacket", 0, 18, 8, 12, 4, .25);
        part(out, "root/right_arm", "right_sleeve", -6, 18, 4, 12, 4, .25);
        part(out, "root/left_arm", "left_sleeve", 6, 18, 4, 12, 4, .25);
        part(out, "root/right_leg", "right_pants", -2, 6, 4, 12, 4, .25);
        part(out, "root/left_leg", "left_pants", 2, 6, 4, 12, 4, .25);
        return out;
    }

    private static void part(List<ModelBox> out, String part, String over, double x, double y, double w, double h, double d, double grown) {
        out.add(box(part, x, y, w, h, d));
        //? if >=26 {
        String layer = part + "/" + over;
        //?} else {
        /*String layer = "root/" + over;
        *///?}
        out.add(box(layer, x, y, w + 2 * grown, h + 2 * grown, d + 2 * grown));
    }

    private static ModelBox box(String part, double x, double y, double w, double h, double d) {
        return new ModelBox(part, (x - w / 2) * S, (y - h / 2) * S, -d / 2 * S, w * S, 0, 0, 0, h * S, 0, 0, 0, d * S);
    }

    private static void fire(Shot s) {
        LivingEntity hit = s.agent ? agent : target, other = s.agent ? target : agent;
        Vec3 from = hit.position().add(s.x, s.y, 7);
        BulletConfig round = XFactory50.bmg50_fmj;
        var b = TurretBlastCheck.bullet(null, round, from, 180F, 0F);
        b.damage = DAMAGE;
        b.setThrower(shooter);
        // a fake player has no client, and its bullets are the server's: this one has, as ClientHits.announced makes it
        var state = ClientHits.state(b);
        state.client = true;
        state.shooter = shooter;
        state.start = Vecs.of(from);
        // else its first tick would start at the eyes of a shooter this near, and not come by the point
        state.eye = state.start;
        state.fall = round.gravity * BulletWay.speed(b);
        double perTick = BulletWay.perTick(b).length();
        state.reach = ClientHitRules.reach(perTick, round.expires);
        taken = ClientHitsBase.taken;
        refused = ClientHitsBase.refused;
        ClientHitsBase.WHY.clear();
        level.addFreshEntity(b);
        bullet = b.getId();
        // the client's own reckoning: where the pose it draws stops the bullet, and the part there
        Vec3 point = ModelHits.clip(hit, from, from.add(0, 0, -14), hit.getBoundingBox()).orElseThrow(() -> new IllegalStateException(s.what + ": past it"));
        Vec3 p = point;
        said = ClientHitRules.zone(ModelHits.head(hit, p), () -> ModelHits.limb(hit, p));
        float age = (float) (from.distanceTo(point) / perTick);
        var claim = new HitReport.Claim(hit.getId(), age, Vecs.of(point), s.lie == Lie.HEAD ? ClientHitRules.HEAD : said);
        if (s.lie == Lie.ASIDE) {
            Vec3 middle = other.position().add(0, other.getBbHeight() / 2, 0);
            claim = new HitReport.Claim(other.getId(), age, Vecs.of(middle), said);
        }
        ClientHits.receive(shooter, new HitReportPayload(List.of(new HitReport.Entry(bullet, Float.POSITIVE_INFINITY, List.of(claim)))));
    }

    private static void result(Shot s, BiConsumer<Boolean, String> judge) {
        long yes = ClientHitsBase.taken - taken, no = ClientHitsBase.refused - refused;
        int counted = -1;
        synchronized (ClientHitsBase.STAND_LOG) {
            for (int[] h : ClientHitsBase.STAND_LOG) if (h[0] == bullet) counted = h[3];
        }
        String numbers = String.format(Locale.ROOT, "the client's part %s, counted as %s, taken %d, refused %d %s", name(said), name(counted), yes, no, ClientHitsBase.WHY);
        boolean good = said == s.zone && (s.lie == Lie.ASIDE ? yes == 0 && no == 1 : yes == 1 && no == 0 && counted == s.zone);
        judge.accept(good, s.what + ": " + numbers);
    }

    private static String name(int zone) {
        return zone == ClientHitRules.HEAD ? "head" : zone == ClientHitRules.LIMB ? "limb" : zone == ClientHitRules.BODY ? "body" : "none";
    }
}
