package acup.gunfeel.fire;

/**
 * Where the client's copy of an entity is going to: the last place the server sent, gone to over a few ticks (26.2: the
 * entity's interpolation). On the living, other players and NTM's bullets (MixinLivingLerp, MixinOtherPlayerLerp,
 * MixinBulletLerp), each keeping it in fields of its own.
 */
public interface FireLerpTarget {
    /** it is on its way there */
    boolean gunfeel$lerping();

    double gunfeel$lerpX();

    double gunfeel$lerpY();

    double gunfeel$lerpZ();
}
