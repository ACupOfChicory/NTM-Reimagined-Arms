package acup.gunfeel;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.particle.CasingParticle;
import com.hbm.particle.casing.Casing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the stands take of NTM that is not the same in its versions; the mod's own such calls are in NtmApi. */
final class StandNtm {
    private StandNtm() {
    }

    /** Every kind of casing, by name: the same order in each run. */
    static List<Casing> casingKinds() {
        //? if >=26 {
        var kinds = new ArrayList<Casing>(((java.util.Map<String, Casing>) hidden(Casing.class, "NAMED", null)).values());
        kinds.sort(Comparator.comparing(Casing::name));
        return kinds;
        //?} else {
        /*var kinds = new ArrayList<Casing>(Casing.casingMap.values());
        kinds.sort(Comparator.comparing(Casing::getName));
        return kinds;
        *///?}
    }

    static String name(Casing kind) {
        //? if >=26 {
        return kind.name();
        //?} else {
        /*return kind.getName();
        *///?}
    }

    /**
     * A casing that does not turn, thrown up at this speed; smoking as long as a shot's or not at all. The seed is for its
     * smoke, which wavers by a random of its own (the older NTM: by one for all casings, seeded alike by each).
     */
    static CasingParticle casing(ClientLevel level, double x, double y, double z, double up, float yaw, float pitch, Casing kind, boolean smoking, long seed) {
        //? if >=26 {
        var c = new CasingParticle(level, x, y, z, 0, up, 0, yaw, pitch, 0F, 0F, kind, smoking ? new com.hbm.particle.casing.CasingSmokeTrail(60, 0.5, 20) : null);
        ((net.minecraft.util.RandomSource) hidden(net.minecraft.client.particle.Particle.class, "random", c)).setSeed(seed);
        return c;
        //?} else {
        /*CasingParticle.rand.setSeed(seed);
        var c = new CasingParticle(level, x, y, z, 0, up, 0, 0F, 0F, kind, smoking, 60, 0.5, 20);
        c.rotationYaw = c.prevRotationYaw = yaw;
        c.rotationPitch = c.prevRotationPitch = pitch;
        return c;
        *///?}
    }

    /** The gun's key as the server has it from a player. */
    static void key(ServerPlayer player, ItemStack stack, KeybindType key, boolean down) {
        //? if >=26 {
        ((GunBaseNTItem) stack.getItem()).onKeyChanged(player, stack, key, down);
        //?} else {
        /*((GunBaseNTItem) stack.getItem()).handleKeybind(player, stack, key, down);
        *///?}
    }

    /** The kick of the view set to this many degrees up, none aside. */
    static void recoil(float up) {
        //? if >=26 {
        try {
            for (String name : List.of("recoilVertical", "recoilHorizontal")) {
                var f = GunBaseNTItem.class.getDeclaredField(name);
                f.setAccessible(true);
                f.setFloat(null, name.equals("recoilVertical") ? up : 0F);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        //?} else {
        /*GunBaseNTItem.recoilVertical = up;
        GunBaseNTItem.recoilHorizontal = 0F;
        *///?}
    }

    //? if >=26 {
    private static Object hidden(Class<?> of, String field, Object from) {
        try {
            var f = of.getDeclaredField(field);
            f.setAccessible(true);
            return f.get(from);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The newest shot of any barrel, as the client has it; 0 without one. */
    static long lastShot(GunBaseNTItem gun) {
        long newest = 0;
        for (int i = 0; i < gun.getConfigCount(); i++) newest = Math.max(newest, com.hbm.client.weapon.GunClientState.getLastShotTime(gun, i));
        return newest;
    }

    /** What the held gun plays now, or null. */
    static com.hbm.render.anim.AnimationPlayback played() {
        return com.hbm.client.HeldItemAnimations.getActiveAnimation();
    }

    /** The same animation, begun this long ago. */
    static void playedFor(long millis) {
        var is = played();
        com.hbm.client.HeldItemAnimations.put(net.minecraft.client.Minecraft.getInstance().player.getInventory().getSelectedSlot(), 0,
                new com.hbm.render.anim.AnimationPlayback(is.item(), com.hbm.util.GameTime.now() - millis, is.clip(), is.hold(), is.timeScale(), is.channels()));
    }
    //?}
}
