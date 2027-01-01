package acup.ntmarms;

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

/** What the stands take of NTM that is not the same in its versions; the mod's own such calls are in NtmApi and NtmClient. */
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

    /** The gun's first magazine with so many of that round in it. */
    static void loaded(ItemStack stack, com.hbm.items.weapon.sedna.BulletConfig round, int rounds) {
        var mag = (com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase) AmmoLock.primary(stack);
        mag.setType(stack, round);
        mag.setAmount(stack, rounds);
    }

    /** A corrupted gun with NTM's mark on it, as its owner has it: without one it hears no key (the older NTM: draws nothing). */
    static ItemStack bound(ItemStack stack) {
        //? if >=26 {
        if (com.hbm.items.weapon.sedna.CorruptedWeapons.isDormant(stack))
            stack.set(com.hbm.items.ModDataComponents.GLOB_BOUND.get(), net.minecraft.util.Unit.INSTANCE);
        //?} else {
        /*if (stack.getItem() instanceof GunBaseNTItem g && g.isInert(stack)) GunBaseNTItem.setCorruptedMeta(stack);
        *///?}
        return stack;
    }

    private static int warm;

    /** Asked once a frame: Crankshaft has built its shaders (20 frames in a row, one lot may follow another). */
    static boolean shadersReady() {
        //? if >=26 {
        warm = dev.engine_room.flywheel.backend.compile.ShaderWarmup.pending() ? 0 : warm + 1;
        return warm >= 20;
        //?} else {
        /*return true;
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

    /** The held gun's animation, as from the server's packet: a shot's kick and its time with it. */
    static void animation(net.minecraft.world.entity.player.Player player, com.hbm.render.anim.AnimationEnums.GunAnimation type) {
        //? if >=26 {
        com.hbm.client.ClientPacketEvents.sednaAnimation(player, player.getMainHandItem(), player.getInventory().getSelectedSlot(), type, 0, 0);
        //?} else {
        /*com.hbm.packet.toclient.HbmAnimationPayload.handleSedna(player, player.getMainHandItem(), player.getInventory().selected, type, 0, 0);
        *///?}
    }

    /** The kick of the view set to this many degrees up, none aside. */
    static void recoil(float up) {
        //? if >=26 {
        var recoil = (acup.ntmarms.mixin.GunRecoilAccess) (Object) ((com.hbm.interfaces.injected.GunWielder)
                net.minecraft.client.Minecraft.getInstance().player).hbm$gunRecoil();
        recoil.ntmarms$setVertical(up);
        recoil.ntmarms$setHorizontal(0F);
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

    /** What the held gun's animation was begun for; only while one plays (NtmClient.playing). */
    static Object playedItem() {
        return com.hbm.client.HeldItemAnimations.getActiveAnimation().item();
    }

    /** The same animation, begun this long ago. */
    static void playedFor(long millis) {
        var is = com.hbm.client.HeldItemAnimations.getActiveAnimation();
        com.hbm.client.HeldItemAnimations.put(net.minecraft.client.Minecraft.getInstance().player.getInventory().getSelectedSlot(), 0,
                new com.hbm.render.anim.AnimationPlayback(is.item(), com.hbm.util.GameTime.now() - millis, is.clip(), is.hold(), is.timeScale(), is.channels()));
    }
    //?}
}
