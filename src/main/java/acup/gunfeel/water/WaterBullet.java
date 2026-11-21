package acup.gunfeel.water;

import net.minecraft.world.entity.Entity;

// What an NTM bullet (EntityBulletBaseMK4) keeps of water between ticks: its speed fraction f (1 in the air, NTM's
// motionMult is multiplied by it, so the tracer, the client and the server agree), how many times it skipped, and
// whether water stopped it, whether it has met water at all, and the shot it was fired in. Mixed into the bullet
// (MixinWaterBullet). Its water state between ticks is core's (LiquidBullet); here what is in the game's types.
public interface WaterBullet extends LiquidBullet {
    // the shot it was fired in: the server's game time when NTM made it. Pellets of one shot are made in one loop, the
    // same tick, and share it (WaterImpact.sameShot)
    long gunfeel$shot();

    void gunfeel$shot(long shot);

    // where an impact this tick ended it (WaterImpact.impact), null: none did. NTM moves a bullet the whole tick's way
    // after its impact, also one that is gone, so its path ends here, not where it is (WaterImpact.touch)
    net.minecraft.world.phys.@org.jspecify.annotations.Nullable Vec3 gunfeel$goneAt();

    void gunfeel$goneAt(net.minecraft.world.phys.@org.jspecify.annotations.Nullable Vec3 at);

    // the level way it last flew (WaterTick.end), of length 1, for the model of a round that sinks (an impact fuze);
    // null: it has flown straight up or down only. NTM turns its yaw to atan2(dX, dZ) of every tick's move, so sinking
    // straight down leaves that 0 (SunkBullets.fuzed)
    net.minecraft.world.phys.@org.jspecify.annotations.Nullable Vec3 gunfeel$sunkHeading();

    void gunfeel$sunkHeading(net.minecraft.world.phys.@org.jspecify.annotations.Nullable Vec3 heading);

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
