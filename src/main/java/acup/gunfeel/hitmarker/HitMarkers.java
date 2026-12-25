package acup.gunfeel.hitmarker;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.entity.projectile.BulletBeamBaseEntity;

import acup.gunfeel.HeadDamage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Server: a player's shot hurt someone, the player is told (HitMarkerPayload) and their client draws the hit marker
// (HitMarkerClient). A shot: the damage of an NTM gun's bullet or beam, or one going through the mod's head and limb
// damage (HeadDamage.attack: NTM's bullets and beams, the legacy ones, the blasts of its rounds and grenades). Only
// damage that went through, after the armour: a hit that took nothing off draws nothing. On the head: HeadDamage's
// part of that hit; a kill: the hit left it dying. One packet a hit: a shotgun's pellets are put together on the client.
public final class HitMarkers {
    private HitMarkers() {
    }

    public static int sent; // the stand

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Post.class, HitMarkers::hurt);
    }

    private static void hurt(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        //? if >=26 {
        if (target.level().isClientSide() || !(e.getInflictedDamage() > 0F)) return;
        //?} else {
        /*// (what absorption took is off getNewDamage already, and is a hit all the same, as in 26.2)
        if (target.level().isClientSide() || !(e.getNewDamage()
                + e.getReduction(net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.ABSORPTION) > 0F)) return;
        *///?}
        if (!(e.getSource().getEntity() instanceof ServerPlayer shooter) || shooter == target) return;
        if (!shot(target, e.getSource())) return;
        sent++;
        PacketDistributor.sendToPlayer(shooter, new HitMarkerPayload(HeadDamage.onHead(target), target.isDeadOrDying() && !totem(target, e.getSource())));
    }

    /** a mob a hurt took out of the world without any damage told (NTM's MASS): to its shooter that is a kill */
    public static void vanished(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        if (target.level().isClientSide() || !(source.getEntity() instanceof ServerPlayer shooter) || !shot(target, source)) return;
        sent++;
        PacketDistributor.sendToPlayer(shooter, new HitMarkerPayload(false, true));
    }

    // by a gun, not by hand
    private static boolean shot(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        var direct = source.getDirectEntity();
        return HeadDamage.inAttack(target) || direct instanceof BulletBaseMK4Entity || direct instanceof BulletBeamBaseEntity;
    }

    // whether a totem is about to save the target: 1.21.1 tells of the damage before it looks for one
    // (LivingEntity.checkTotemDeathProtection, the same conditions), 26.2 after, the target alive again by then
    private static boolean totem(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        //? if >=26 {
        return false;
        //?} else {
        /*return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && target.isHolding(net.minecraft.world.item.Items.TOTEM_OF_UNDYING);
        *///?}
    }
}
