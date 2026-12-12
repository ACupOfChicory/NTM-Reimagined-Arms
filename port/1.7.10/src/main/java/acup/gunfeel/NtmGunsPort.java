package acup.gunfeel;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleReload;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import acup.gunfeel.heat.OverheatBase;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;

/**
 * 1.7.10's NTM guns for core (26.2: NtmGunsPort over AiGunner.Guns): the stack in the body's hand now, read live, config
 * 0 and receiver 0. 1.7.10 has no off hand, so that one is empty, and an empty hand is null, which NTM's getters do not
 * take: each read looks for the gun first.
 * <p>
 * What the mod itself adds to these guns on 26.2 is not in the port yet, and reads as plain NTM: no Duplex rounds
 * (DUPLEX is 0), no GL-54 magazines, barrels always cold ({@link #heat}). {@link #loadRound} locks a belt as 26.2 does,
 * but NTM's belt goes on feeding a mob its first round until the ammo lock reads that value.
 */
final class NtmGunsPort implements NtmGuns {
    /** the ammo lock's value on a gun (26.2: AmmoLock.KEY) */
    private static final String LOCK = "gunfeel_ammolock";

    // core's numbers by NTM's states' names, in NTM's own order, -1 for one core has none for; made the first time a
    // state is asked for, not when Wiring makes the port
    private static final class States {
        static final int[] OF = states();
    }

    private static int[] states() {
        ItemGunBaseNT.GunState[] all = ItemGunBaseNT.GunState.values();
        int[] out = new int[all.length];
        for (int i = 0; i < all.length; i++) {
            out[i] = switch (all[i].name()) {
                case "IDLE" -> IDLE;
                case "RELOADING" -> RELOADING;
                case "COOLDOWN" -> COOLDOWN;
                case "JAMMED" -> JAMMED;
                case "DRAWING" -> DRAWING;
                default -> -1;
            };
        }
        return out;
    }

    /**
     * NTM's lasers a gun shoots (26.2: BeamLasers.FIELDS, and the Shredder's anthrax, which 1.7.10's NTM has), by name:
     * a round another NTM has not is left out. Not every beam is one (tau, coil, lightning are not).
     */
    static final class Lasers {
        static final String[][] FIELDS = {
                {"XFactoryEnergy", "energy_las", "energy_las_overcharge", "energy_las_ir", "energy_emerald", "energy_emerald_overcharge",
                        "energy_emerald_ir"},
                {"XFactory762mm", "energy_lacunae", "energy_lacunae_overcharge", "energy_lacunae_ir"},
                {"XFactory12ga", "g12_shredder", "g12_shredder_slug", "g12_shredder_flechette", "g12_shredder_magnum",
                        "g12_shredder_explosive", "g12_shredder_phosphorus", "g12_shredder_anthrax"}};
        private static final Set<BulletConfig> ALL = find();

        private Lasers() {
        }

        private static Set<BulletConfig> find() {
            Set<BulletConfig> out = Collections.newSetFromMap(new IdentityHashMap<>());
            for (String[] f : FIELDS) {
                for (int i = 1; i < f.length; i++) {
                    try {
                        Object round = Class.forName("com.hbm.items.weapon.sedna.factory." + f[0]).getField(f[i]).get(null);
                        if (round instanceof BulletConfig b) out.add(b);
                    } catch (ReflectiveOperationException | LinkageError e) {
                        GunFeel.LOGGER.warn("NTM has no laser round {}.{}", f[0], f[i]);
                    }
                }
            }
            return out;
        }

        static boolean is(BulletConfig round) {
            return ALL.contains(round);
        }
    }

    private static @Nullable ItemStack stack(Body holder, int hand) {
        return hand == Body.MAIN_HAND && EntityBody.entity(holder) instanceof EntityLivingBase l ? l.getHeldItem() : null;
    }

    private static @Nullable ItemGunBaseNT gun(@Nullable ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGunBaseNT gun ? gun : null;
    }

    /** the stack in a hand that must hold a gun */
    private static ItemStack held(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        if (gun(stack) == null) throw new IllegalStateException("no gun in the hand");
        return stack;
    }

    private static Receiver receiver(ItemStack stack) {
        return ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack)[0];
    }

    /** null with no gun, and where NTM threw on the way */
    private static @Nullable IMagazine<?> magazine(@Nullable ItemStack stack) {
        if (gun(stack) == null) return null;
        try {
            return receiver(stack).getMagazine(stack);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** the gun's first magazine (26.2: AmmoLock.primary), not caught */
    static @Nullable IMagazine<?> primary(@Nullable ItemStack stack) {
        ItemGunBaseNT gun = gun(stack);
        if (gun == null || gun.getConfigCount() == 0) return null;
        Receiver[] receivers = gun.getConfig(stack, 0).getReceivers(stack);
        return receivers == null || receivers.length == 0 ? null : receivers[0].getMagazine(stack);
    }

    /** the rounds a magazine takes, in NTM's order (26.2: AmmoLock.accepted) */
    static List<BulletConfig> accepted(@Nullable IMagazine<?> mag) {
        if (mag instanceof MagazineSingleTypeBase s) return s.acceptedBullets;
        if (mag instanceof MagazineBelt b) return b.acceptedBullets;
        return Collections.emptyList();
    }

    @Override
    public boolean isGun(Body holder, int hand) {
        return gun(stack(holder, hand)) != null;
    }

    @Override
    public int loaded(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        return magazine(stack) instanceof MagazineSingleTypeBase mag ? mag.getAmount(stack, null) : -1;
    }

    @Override
    public int capacity(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        IMagazine<?> mag = magazine(stack);
        return mag == null ? 0 : mag.getCapacity(stack);
    }

    @Override
    public int state(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        if (gun(stack) == null) return -1;
        ItemGunBaseNT.GunState s = ItemGunBaseNT.getState(stack, 0);
        return s == null ? -1 : States.OF[s.ordinal()];
    }

    @Override
    public boolean bullet(Body holder, int hand, float[] out) {
        ItemStack stack = stack(holder, hand);
        IMagazine<?> mag = magazine(stack);
        if (mag == null || !(mag.getType(stack, null) instanceof BulletConfig b)) return false;
        out[B_VELOCITY] = b.velocity;
        out[B_SPREAD] = b.spread;
        out[B_PROJECTILES_MAX] = b.projectilesMax;
        out[B_DAMAGE_MULT] = b.damageMult;
        out[B_DUPLEX] = 0F;
        return true;
    }

    @Override
    public void receiver(Body holder, int hand, int mask, float[] out) {
        ItemStack stack = held(holder, hand);
        Receiver r = receiver(stack);
        if ((mask & 1 << R_INNATE_SPREAD) != 0) out[R_INNATE_SPREAD] = r.getInnateSpread(stack);
        if ((mask & 1 << R_AMMO_SPREAD) != 0) out[R_AMMO_SPREAD] = r.getAmmoSpread(stack);
        if ((mask & 1 << R_HIPFIRE_SPREAD) != 0) out[R_HIPFIRE_SPREAD] = r.getHipfireSpread(stack);
        if ((mask & 1 << R_BASE_DAMAGE) != 0) out[R_BASE_DAMAGE] = r.getBaseDamage(stack);
        if ((mask & 1 << R_DELAY_AFTER_FIRE) != 0) out[R_DELAY_AFTER_FIRE] = r.getDelayAfterFire(stack);
        if ((mask & 1 << R_RELOAD_BEGIN) != 0) out[R_RELOAD_BEGIN] = r.getReloadBeginDuration(stack);
        if ((mask & 1 << R_RELOAD_END) != 0) out[R_RELOAD_END] = r.getReloadEndDuration(stack);
        if ((mask & 1 << R_COCK_ON_EMPTY_PRE) != 0) out[R_COCK_ON_EMPTY_PRE] = r.getReloadCockOnEmptyPre(stack);
        if ((mask & 1 << R_COCK_ON_EMPTY_POST) != 0) out[R_COCK_ON_EMPTY_POST] = r.getReloadCockOnEmptyPost(stack);
    }

    @Override
    public boolean muzzle(Body holder, int hand, boolean scoped, double[] out) {
        ItemStack stack = held(holder, hand);
        Receiver r = receiver(stack);
        Vec3 off = scoped ? r.getProjectileOffsetScoped(stack) : r.getProjectileOffset(stack);
        if (off == null) return false;
        out[0] = off.xCoord;
        out[1] = off.yCoord;
        out[2] = off.zCoord;
        return true;
    }

    @Override
    public int fireTraits(Body holder, int hand, float[] out) {
        ItemStack stack = held(holder, hand);
        try {
            Receiver rec = receiver(stack);
            IMagazine<?> mag = rec.getMagazine(stack);
            if (mag == null) return NO_ROUNDS;
            out[T_REFIRE] = rec.getRefireOnHold(stack) ? 1F : 0F;
            out[T_DELAY] = rec.getDelayAfterFire(stack);
            if (mag.getType(stack, null) instanceof BulletConfig b) {
                out[T_BULLET] = 1F;
                out[T_VELOCITY] = b.velocity;
                out[T_LASER] = Lasers.is(b) ? 1F : 0F;
            } else {
                out[T_BULLET] = 0F;
                out[T_VELOCITY] = 0F;
                out[T_LASER] = 0F;
            }
            boolean single = mag instanceof MagazineSingleTypeBase;
            out[T_SINGLE] = single ? 1F : 0F;
            return single ? mag.getCapacity(stack) : 0;
        } catch (RuntimeException e) {
            // a magazine that wants an inventory
            return NO_ROUNDS;
        }
    }

    @Override
    public int rounds(Body holder, int hand, int[] out) {
        IMagazine<?> mag;
        try {
            mag = primary(stack(holder, hand));
        } catch (RuntimeException e) {
            return -1;
        }
        if (mag == null) return -1;
        List<BulletConfig> accepted = accepted(mag);
        int n = accepted.size();
        for (int i = 0; i < n && i < out.length; i++) out[i] = RoundNumbers.number(accepted.get(i));
        return n;
    }

    @Override
    public boolean aiming(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        return stack != null && ItemGunBaseNT.getIsAiming(stack);
    }

    @Override
    public int heatGun(Body holder, int hand) {
        ItemGunBaseNT gun = gun(stack(holder, hand));
        if (gun == null) return -1;
        String id = ItemNames.of(gun);
        for (OverheatBase.Gun g : GUNS) if (g.id.equals(id)) return g.ordinal();
        return -1;
    }

    private static final OverheatBase.Gun[] GUNS = OverheatBase.Gun.values();

    /** nothing heats a barrel here yet */
    @Override
    public float heat(Body holder, int hand, long now) {
        return 0F;
    }

    @Override
    public void key(Body holder, int hand, int key, boolean down) {
        ItemStack stack = held(holder, hand);
        EnumKeybind k = switch (key) {
            case PRIMARY -> EnumKeybind.GUN_PRIMARY;
            case RELOAD -> EnumKeybind.RELOAD;
            default -> throw new IllegalArgumentException("key " + key);
        };
        ((ItemGunBaseNT) stack.getItem()).handleKeybind((EntityLivingBase) EntityBody.entity(holder), null, stack, k, down);
    }

    @Override
    public int loadRound(Body holder, int hand, int round) {
        ItemStack stack = held(holder, hand);
        BulletConfig type = RoundNumbers.round(round);
        IMagazine<?> mag = primary(stack);
        int id = BulletConfig.configs.indexOf(type);
        if (id < 0) return LOAD_UNLISTED;
        if (mag instanceof MagazineBelt) {
            // a belt feeds its first type from nothing; locked, the type it has alone
            MagazineBelt.setMagType(stack, id);
            ItemGunBaseNT.setValueInt(stack, LOCK, 1);
            return LOAD_BELT;
        }
        if (mag instanceof MagazineSingleTypeBase single) {
            single.setType(stack, type);
            return LOAD_SINGLE;
        }
        return LOAD_OTHER;
    }

    @Override
    public int settle(Body holder, int hand, IntUnaryOperator settle) {
        ItemStack stack = stack(holder, hand);
        if (!(magazine(stack) instanceof MagazineSingleTypeBase mag)) return NO_ROUNDS;
        int now = mag.getAmount(stack, null);
        int keep = settle.applyAsInt(now);
        if (keep != now) mag.setAmount(stack, keep);
        return now;
    }

    @Override
    public int fill(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        IMagazine<?> mag = magazine(stack);
        if (mag == null) return NO_ROUNDS;
        mag.reloadAction(stack, null);
        return mag instanceof MagazineSingleTypeBase ? mag.getAmount(stack, null) : -1;
    }

    // 26.2: EuphImmunity.reachOf
    @Override
    public int reach(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        ItemGunBaseNT gun = gun(stack);
        if (gun == null) return 0;
        int most = 0;
        for (int c = 0; c < gun.getConfigCount(); c++) {
            Receiver[] recs = gun.getConfig(stack, c).getReceivers(stack);
            if (recs.length == 0) continue;
            Receiver rec = recs[0];
            IMagazine<?> mag = rec.getMagazine(stack);
            int cycles = mag instanceof MagazineSingleReload ? Math.max(0, mag.getCapacity(stack) - 1) : 0;
            int t = rec.getDelayAfterFire(stack) + rec.getReloadCockOnEmptyPre(stack) + rec.getReloadBeginDuration(stack)
                    + cycles * rec.getReloadCycleDuration(stack) + rec.getReloadEndDuration(stack) + rec.getReloadCockOnEmptyPost(stack);
            most = Math.max(most, t);
        }
        return most;
    }

    // 26.2: DamageCap.Reads.maxDelay
    @Override
    public int maxDelay(Body holder, int hand) {
        ItemStack stack = stack(holder, hand);
        ItemGunBaseNT gun = gun(stack);
        if (gun == null) return 0;
        int out = 0;
        for (int i = 0; i < gun.getConfigCount(); i++) {
            GunConfig config = gun.getConfig(stack, i);
            if (config == null) continue;
            for (Receiver r : config.getReceivers(stack)) out = Math.max(out, r.getDelayAfterFire(stack));
        }
        return out;
    }
}
