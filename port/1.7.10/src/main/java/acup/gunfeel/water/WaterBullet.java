package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vec3d;
import net.minecraft.entity.Entity;

// What an NTM bullet (EntityBulletBaseMK4) keeps of water between ticks: its speed fraction f (1 in the air, NTM's
// motionMult is multiplied by it, so the tracer, the client and the server agree), how many times it skipped, and
// whether water stopped it, whether it has met water at all, and the shot it was fired in. Mixed into the bullet
// (MixinWaterBullet). Its water state between ticks is core's (LiquidBullet); here the rest.
public interface WaterBullet extends LiquidBullet {
    // the shot it was fired in: the server's game time when NTM made it. Pellets of one shot are made in one loop, the
    // same tick, and share it (WaterImpact.sameShot)
    long gunfeel$shot();

    void gunfeel$shot(long shot);

    // where an impact this tick ended it (WaterImpact.impact), null: none did. NTM moves a bullet the whole tick's way
    // after its impact, also one that is gone, so its path ends here, not where it is (WaterImpact.touch)
    @Nullable Vec3d gunfeel$goneAt();

    void gunfeel$goneAt(@Nullable Vec3d at);

    // the level way it last flew (WaterTick.end), of length 1; null: it has flown straight up or down only
    @Nullable Vec3d gunfeel$sunkHeading();

    void gunfeel$sunkHeading(@Nullable Vec3d heading);

    // when the server last sent the client this bullet's motion, 0: never (WaterTick.announce). NTM 1.7.10 sends none by
    // itself: a client's copy with no motion yet is no sunk one (SunkBullets.sinking)
    long gunfeel$sent();

    void gunfeel$sent(long sent);

    static double f(Entity bullet) {
        return bullet instanceof WaterBullet w ? w.gunfeel$waterF() : 1.0;
    }

    // the bullet's path this tick went through liquid, or it is in one (for the effects: bubbles, the muzzle)
    static boolean inWater(Entity bullet) {
        if (!(bullet instanceof WaterBullet w)) return false;
        LiquidPath.Result r = w.gunfeel$waterTick();
        return r != null && (r.water > 0 || r.inLiquid(r.end()));
    }

    // it has met water this flight, or water stopped it: a bullet that touches other bullets (WaterImpact.touch)
    static boolean met(Entity bullet) {
        return bullet instanceof WaterBullet w && (w.gunfeel$waterMet() || w.gunfeel$waterStopped());
    }

    static boolean stopped(Entity bullet) {
        return bullet instanceof WaterBullet w && w.gunfeel$waterStopped();
    }
}
