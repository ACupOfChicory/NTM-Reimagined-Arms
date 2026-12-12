package acup.gunfeel;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import acup.gunfeel.host.Body;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

/**
 * The living spread (26.2: Spread, where the settings are told of): NTM's bullet spread by the shooter's state. The
 * settings' steps are LivingSpread's and the arithmetic SpreadModel's (core); here the shooter's state and its bloom.
 */
public final class Spread {
    // per shooter: its bloom (LivingSpread.Bloom)
    private static final Map<EntityLivingBase, LivingSpread.Bloom> BLOOM = new WeakHashMap<>();
    // the test log: the game tick of each shooter's last logged shot (the first call in a tick is the shot)
    private static final Map<EntityLivingBase, Long> LOGGED = new WeakHashMap<>();
    // a query, not a shot (the dynamic crosshair's, every frame): not in the test log
    private static final ThreadLocal<Boolean> QUERY = ThreadLocal.withInitial(() -> false);

    private Spread() {
    }

    /** {@code spread} worked out as a query, not a shot: the test log leaves it out */
    public static float quietly(Supplier<Float> spread) {
        boolean was = QUERY.get();
        QUERY.set(true);
        try {
            return spread.get();
        } finally {
            QUERY.set(was);
        }
    }

    public static float apply(EntityLivingBase e, ItemStack stack, boolean aim, float spread) {
        String gun = ItemNames.of(stack.getItem());
        boolean log = WorldLog.on(e.worldObj) && !QUERY.get();
        float[] l = log ? new float[7] : null;
        float total = LivingSpread.apply(EntityBody.of(e), gun, aim, spread, SHOOTER, l);
        if (log) {
            long now = e.worldObj.getTotalWorldTime();
            Long last = LOGGED.put(e, now);
            if (last == null || last != now)
                WorldLog.at(e.worldObj, -1, "spread", "who", e.getCommandSenderName(), "gun", gun, "aim", aim, "crawl", l[5] != 0F, "sneak", l[6] != 0F,
                        "sprint", e.isSprinting(), "air", inAir(e), "pace", l[1], "armor", l[2], "base", l[0], "mult", l[3], "bloom", l[4], "total", total);
        }
        return total;
    }

    /** in the air for the spread (spreadAir) */
    static boolean inAir(EntityLivingBase e) {
        return LivingSpread.inAir(EntityBody.of(e));
    }

    private static final LivingSpread.Shooter SHOOTER = new LivingSpread.Shooter() {
        // the power armour's share (PowerArmor.spread) waits for foxtrot's PowerArmor
        @Override
        public float armor(Body b, String gun) {
            return 1F;
        }

        // per shooter on the server (a client's crosshair shows none)
        @Override
        public float bloom(Body b, String gun, float perShot) {
            EntityLivingBase e = (EntityLivingBase) EntityBody.entity(b);
            if (e.worldObj.isRemote) return 0F;
            return BLOOM.computeIfAbsent(e, k -> new LivingSpread.Bloom()).shot(gun, e.worldObj.getTotalWorldTime(), perShot);
        }
    };
}
