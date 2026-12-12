package acup.gunfeel;

import net.minecraft.entity.Entity;

// STUB of the server part's Duplex (26.2; core's DuplexBase with its DuplexShots port): MixinDuplexShot calls it, it
// places nothing yet.
public final class Duplex {
    private Duplex() {
    }

    /** a shot starts or is over (Lego.doStandardFire) */
    public static void shotStart() {
    }

    /** one of the shot's bullets, just before it goes into the world */
    public static void place(Entity e) {
    }
}
