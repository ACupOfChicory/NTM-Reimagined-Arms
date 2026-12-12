package acup.gunfeel.ammo;

import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;

import acup.gunfeel.GunFeel;
import acup.gunfeel.host.DuplexShots;
import acup.gunfeel.mixins.early.EntityRandomAccess;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.util.MovingObjectPosition;

/**
 * The Duplex rounds, 5.56 and 7.62 (26.2: Duplex): two bullets a shot (DuplexRule), each the same gun's SP round in all
 * but its damage, DuplexRule.SHARE of the SP's. Go where NTM's SP round of the calibre goes. The rear bullet is set by
 * MixinDuplexShot as the shot adds it to the world.
 */
public final class Duplex {
    private static @Nullable Item itemR556, itemR762;
    private static @Nullable BulletConfig r556, r762;

    private Duplex() {
    }

    public static void register() {
        itemR556 = NewAmmo.item("ammo_r556_duplex");
        itemR762 = NewAmmo.item("ammo_r762_duplex");
    }

    public static @Nullable BulletConfig r556() {
        return r556;
    }

    public static @Nullable BulletConfig r762() {
        return r762;
    }

    public static @Nullable Item itemR556() {
        return itemR556;
    }

    public static @Nullable Item itemR762() {
        return itemR762;
    }

    public static boolean is(@Nullable BulletConfig c) {
        return c != null && (c == r556 || c == r762);
    }

    public static synchronized void setup() {
        if (r556 != null) return;
        r556 = make(XFactory556mm.r556_sp, itemR556);
        r762 = make(XFactory762mm.r762_sp, itemR762);
        int a = NewAmmo.addTo(r556, g -> true, acc -> acc.contains(XFactory556mm.r556_sp));
        int b = NewAmmo.addTo(r762, g -> true, acc -> acc.contains(XFactory762mm.r762_sp));
        GunFeel.LOGGER.info("The Duplex rounds: configs {} and {}, in {} and {} magazines", r556.id, r762.id, a, b);
    }

    // the SP round with its item, two bullets, each hit SHARE of the SP's
    private static BulletConfig make(BulletConfig sp, Item item) {
        BulletConfig c = sp.clone().setItem(item).setProjectiles(2);
        BiConsumer<EntityBulletBaseMK4, MovingObjectPosition> hit = sp.onEntityHit;
        c.onEntityHit = (bullet, mop) -> {
            // (26.2 with the balance: the scheme's SP pair of the gun, BalanceFinal.shareOf; not in the port yet)
            bullet.damage *= DuplexRule.SHARE;
            if (hit != null) hit.accept(bullet, mop);
        };
        return c;
    }

    /** a shot begins, or is over: no front bullet */
    public static void shotStart() {
        DuplexBase.shotStart();
    }

    /**
     * a bullet of the shot about to be added to the world: a Duplex one either becomes the front one, or is the rear one
     * of the front before it and is set behind it, off its heading (DuplexRule.rear)
     */
    public static void place(Entity e) {
        DuplexBase.place(e);
    }

    /** 1.7.10's live bullets for the Duplex pair. */
    public static final class Reads implements DuplexShots {
        @Override public boolean duplex(Object e) { return e instanceof EntityBulletBaseMK4 b && is(b.config); }
        @Override public @Nullable Object thrower(Object b) { return ((EntityBulletBaseMK4) b).getThrower(); }
        @Override public double mx(Object b) { return ((EntityBulletBaseMK4) b).motionX; }
        @Override public double my(Object b) { return ((EntityBulletBaseMK4) b).motionY; }
        @Override public double mz(Object b) { return ((EntityBulletBaseMK4) b).motionZ; }
        @Override public double px(Object b) { return ((EntityBulletBaseMK4) b).posX; }
        @Override public double py(Object b) { return ((EntityBulletBaseMK4) b).posY; }
        @Override public double pz(Object b) { return ((EntityBulletBaseMK4) b).posZ; }
        @Override public double gaussian(Object b) { return ((EntityRandomAccess) b).gunfeel$rand().nextGaussian(); }

        @Override
        public void write(Object rear, double mx, double my, double mz, float yaw, float pitch, double ax, double ay, double az) {
            EntityBulletBaseMK4 b = (EntityBulletBaseMK4) rear;
            b.motionX = mx;
            b.motionY = my;
            b.motionZ = mz;
            b.rotationYaw = yaw;
            b.prevRotationYaw = yaw;
            b.rotationPitch = pitch;
            b.prevRotationPitch = pitch;
            b.setPosition(ax, ay, az);
            b.prevPosX = ax;
            b.prevPosY = ay;
            b.prevPosZ = az;
            b.lastTickPosX = ax;
            b.lastTickPosY = ay;
            b.lastTickPosZ = az;
        }
    }
}
