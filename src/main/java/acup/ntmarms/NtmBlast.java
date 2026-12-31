package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import com.hbm.explosion.vanillant.ComposableExplosion;
//? if >=26 {
import com.hbm.explosion.vanillant.standard.ExplosionEntityProcessor;
//?} else {
/*import com.hbm.explosion.vanillant.interfaces.IEntityProcessor;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
*///?}

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What our code reads of NTM's own blast. NTM NEXT 1.0.5 made it a kind of the game's explosion with the game's getters;
 * the older one has fields and is no explosion of the game's.
 */
public final class NtmBlast {
    private NtmBlast() {
    }

    /**
     * Whether the game's explosion is NTM's own blast. Those send ExplosionEvent.Detonate since 1.0.5, and our mixins
     * have told of them already where they go off: a listener for the game's blasts leaves them out, or each would be
     * felt twice, the second time at twice its size.
     */
    public static boolean own(@Nullable Explosion explosion) {
        //? if >=26 {
        return explosion instanceof ComposableExplosion;
        //?} else {
        /*return false;
        *///?}
    }

    public static Level level(ComposableExplosion blast) {
        //? if >=26 {
        return blast.level();
        //?} else {
        /*return blast.world;
        *///?}
    }

    public static double x(ComposableExplosion blast) {
        //? if >=26 {
        return blast.getX();
        //?} else {
        /*return blast.posX;
        *///?}
    }

    public static double y(ComposableExplosion blast) {
        //? if >=26 {
        return blast.getY();
        //?} else {
        /*return blast.posY;
        *///?}
    }

    public static double z(ComposableExplosion blast) {
        //? if >=26 {
        return blast.getZ();
        //?} else {
        /*return blast.posZ;
        *///?}
    }

    public static Vec3 at(ComposableExplosion blast) {
        return new Vec3(x(blast), y(blast), z(blast));
    }

    /** NTM's size: half of how far the blast hurts */
    public static float size(ComposableExplosion blast) {
        //? if >=26 {
        return blast.radius();
        //?} else {
        /*return blast.size;
        *///?}
    }

    /** what went off (the shell, the grenade) or, for a blast without one, who set it off */
    public static @Nullable Entity source(ComposableExplosion blast) {
        //? if >=26 {
        return blast.getDirectSourceEntity();
        //?} else {
        /*return blast.exploder;
        *///?}
    }

    /** what {@code blast} does to the creatures in its reach, the players pushed too */
    //? if >=26 {
    public static ComposableExplosion hurt(ComposableExplosion blast, ExplosionEntityProcessor processor) {
        return blast.entityProcessor(processor);
    }
    //?} else {
    /*public static ComposableExplosion hurt(ComposableExplosion blast, IEntityProcessor processor) {
        blast.setEntityProcessor(processor);
        blast.setPlayerProcessor(new PlayerProcessorStandard());
        return blast;
    }
    *///?}
}
