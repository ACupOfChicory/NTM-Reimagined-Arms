package acup.gunfeel;

import java.util.List;
import java.util.function.BiConsumer;

import com.hbm.blockentity.door.DoorBlockEntity;
import com.hbm.blockentity.machine.CargoElevatorBlockEntity;
import com.hbm.blocks.generic.GenericDoorBlock;
import com.hbm.extprop.LivingHazards;
import com.hbm.extprop.PlayerState;
import com.hbm.handler.KeybindType;
import com.hbm.inventory.material.MaterialShape;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunAnimationActions;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.particle.casing.Casing;
import com.hbm.particle.casing.CasingShape;

import acup.gunfeel.water.AmmoModels;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * NTM's members that are not the same in NTM NEXT 1.0.5 (26.2) and Decentralized Edition (1.21.1), each in one place
 * for all the shared code, as McApi is for Minecraft's. A class that only has another name is a line of renames.txt.
 */
public final class NtmApi {
    /** the colours NTM gives a brass case and a 12 gauge shell's head */
    //? if >=26 {
    public static final int CASE_BRASS = Casing.BRASS, CASE_12GA = Casing.GAUGE_12;
    //?} else {
    /*public static final int CASE_BRASS = Casing.COLOR_CASE_BRASS, CASE_12GA = Casing.COLOR_CASE_12GA;
    *///?}

    private NtmApi() {
    }

    /**
     * What to ask a gun for its own numbers with, nothing fitted to it, while its stacks cannot be made yet (the common
     * setup): NTM 1.0.5 looks up what is fitted in any stack it is given, Decentralized Edition takes none
     */
    public static ItemStack unfitted() {
        //? if >=26 {
        return ItemStack.EMPTY;
        //?} else {
        /*return null;
        *///?}
    }

    public static Receiver[] receivers(GunConfig config, ItemStack stack) {
        //? if >=26 {
        return config.getReceivers(stack).toArray(new Receiver[0]);
        //?} else {
        /*return config.getReceivers(stack);
        *///?}
    }

    /** the damage source NTM makes for a hit of this round, with no shooter for a turret's */
    public static DamageSource source(Entity projectile, @Nullable LivingEntity shooter, BulletConfig round) {
        //? if >=26 {
        return BulletConfig.getDamage(projectile.level(), projectile, shooter, round.dmgClass);
        //?} else {
        /*return BulletConfig.getDamage(projectile, shooter, round.dmgClass);
        *///?}
    }

    public static PlayerState player(Player player) {
        //? if >=26 {
        return PlayerState.getOrCreate(player);
        //?} else {
        /*return PlayerState.getData(player);
        *///?}
    }

    public static boolean held(PlayerState state, KeybindType key) {
        //? if >=26 {
        return state.held(key);
        //?} else {
        /*return state.getKeyPressed(key);
        *///?}
    }

    public static LivingHazards hazards(LivingEntity entity) {
        //? if >=26 {
        return LivingHazards.getOrCreate(entity);
        //?} else {
        /*return LivingHazards.getData(entity);
        *///?}
    }

    /** a door's: 0 shut, 1 open, 2 shutting, 3 opening */
    public static int phase(DoorBlockEntity door) {
        //? if >=26 {
        return door.phase;
        //?} else {
        /*return door.state;
        *///?}
    }

    //? if >=26 {
    /** the blast door's, counted as phase counts it. Its state says open as soon as it starts to move */
    public static int phase(com.hbm.blockentity.door.BlastDoorBlockEntity door) {
        return blastPhase(door.phase, door.retracting);
    }

    // the numbers apart from the block entity: a test cannot load it outside the game
    static int blastPhase(int phase, boolean retracting) {
        return switch (phase) {
            case com.hbm.blockentity.door.BlastDoorBlockEntity.SEALED -> 0;
            case com.hbm.blockentity.door.BlastDoorBlockEntity.RETRACTED -> 1;
            default -> retracting ? 3 : 2;
        };
    }
    //?}

    /** the blocks the cargo elevator's platform stands above its base */
    public static double extension(CargoElevatorBlockEntity elevator) {
        //? if >=26 {
        return elevator.extension();
        //?} else {
        /*return elevator.extension;
        *///?}
    }

    /** how many blocks up the cargo elevator's sections go */
    public static int height(CargoElevatorBlockEntity elevator) {
        //? if >=26 {
        return elevator.height();
        //?} else {
        /*return elevator.height;
        *///?}
    }

    /** the state with a door's first colouring; in 1.0.5 each door has a property of its own, or none */
    public static BlockState firstSkin(BlockState state) {
        //? if >=26 {
        return state.getBlock() instanceof GenericDoorBlock door ? door.withSkin(state, 0) : state;
        //?} else {
        /*return state.hasProperty(GenericDoorBlock.SKIN) ? state.setValue(GenericDoorBlock.SKIN, 0) : state;
        *///?}
    }

    /** steel, high-speed steel, desh, ferrouranium, technetium steel */
    public static List<com.hbm.inventory.material.Material> mechanismMaterials() {
        //? if >=26 {
        return List.of(com.hbm.inventory.material.Materials.STEEL, com.hbm.inventory.material.Materials.DURA_STEEL, com.hbm.inventory.material.Materials.WORKERS_ALLOY, com.hbm.inventory.material.Materials.FERROURANIUM, com.hbm.inventory.material.Materials.TC_ALLOY);
        //?} else {
        /*return List.of(com.hbm.inventory.material.Materials.MAT_STEEL, com.hbm.inventory.material.Materials.MAT_DURA, com.hbm.inventory.material.Materials.MAT_DESH, com.hbm.inventory.material.Materials.MAT_FERRO, com.hbm.inventory.material.Materials.MAT_TCALLOY);
        *///?}
    }

    /** NTM makes an item of this shape for the material (before Autogen.register) */
    public static void addShape(com.hbm.inventory.material.Material material, MaterialShape shape) {
        //? if >=26 {
        material.addAutoShapes(shape);
        //?} else {
        /*material.autogen.add(shape);
        *///?}
    }

    /**
     * The drops of plasma a round of the Shredder bursts into, null for another round. Its beam hurts nobody it strikes: the
     * drops fly out of the place at random. Beside a block its flash hurts by itself.
     */
    public static @Nullable BulletConfig drops(BulletConfig round) {
        if (round == XFactory12ga.g12_shredder) return XFactory12ga.g12_sub;
        if (round == XFactory12ga.g12_shredder_slug) return XFactory12ga.g12_sub_slug;
        if (round == XFactory12ga.g12_shredder_flechette) return XFactory12ga.g12_sub_flechette;
        if (round == XFactory12ga.g12_shredder_magnum) return XFactory12ga.g12_sub_magnum;
        if (round == XFactory12ga.g12_shredder_explosive) return XFactory12ga.g12_sub_explosive;
        if (round == XFactory12ga.g12_shredder_phosphorus) return XFactory12ga.g12_sub_phosphorus;
        if (round == XFactory12ga.g12_shredder_anthrax) return XFactory12ga.g12_sub_anthrax;
        return null;
    }

    /** What the G3 does along its animations: its sounds, cases and the like. */
    public static BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> g3Sounds() {
        //? if >=26 {
        return GunAnimationActions.G3;
        //?} else {
        /*return GunAnimationActions.ORCHESTRA_G3;
        *///?}
    }

    /** As g3Sounds, of the Sexy, the Heretic and the Shredder. */
    public static BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> sexySounds() {
        //? if >=26 {
        return GunAnimationActions.SHREDDER_SEXY;
        //?} else {
        /*return GunAnimationActions.ORCHESTRA_SHREDDER_SEXY;
        *///?}
    }

    /** a kind of spent casing put into NTM's list under its name; a colour for each part of the shape, in its order */
    public static Casing casing(String name, CasingShape shape, float scale, int... colors) {
        //? if >=26 {
        return Casing.template(shape).tints(colors).scale(scale).register(name);
        //?} else {
        /*return new Casing(shape).setColor(colors).setScale(scale).register(name);
        *///?}
    }

    /** a kind of spent casing as NTM draws it, its shape and scale; null for none */
    public static AmmoModels.Casing size(@Nullable Casing casing) {
        //? if >=26 {
        return casing == null ? null : new AmmoModels.Casing(casing.shape().name(), casing.scaleX(), casing.scaleY(), casing.scaleZ());
        //?} else {
        /*return casing == null || casing.getType() == null ? null
                : new AmmoModels.Casing(casing.getType().name(), casing.getScaleX(), casing.getScaleY(), casing.getScaleZ());
        *///?}
    }

    /** the magazine's item on the HUD, null for none */
    public static @Nullable ItemStack hudIcon(Magazine<?> mag, ItemStack gun, Player player) {
        //? if >=26 {
        return mag.getIconForHud(gun, player);
        //?} else {
        /*return mag.getIconForHUD(gun, player);
        *///?}
    }

    /** the rounds in it and its room, as NTM's HUD writes them */
    public static String hudState(Magazine<?> mag, ItemStack gun, Player player) {
        //? if >=26 {
        return mag.getAmmoStateForHud(gun, player);
        //?} else {
        /*return mag.reportAmmoStateForHUD(gun, player);
        *///?}
    }

    /** a gun's key pressed or let go, as from the player's own keyboard */
    public static void key(GunBaseNTItem gun, ServerPlayer player, ItemStack stack, KeybindType key, boolean down) {
        //? if >=26 {
        gun.handleKeybind(player, player.getInventory(), stack, key, down);
        //?} else {
        /*gun.handleKeybind(player, stack, key, down);
        *///?}
    }

    /** the rounds in an ammo bag, null for any other item */
    public static Container ammoBag(ItemStack stack) {
        //? if >=26 {
        return com.hbm.items.tool.AmmoBagItem.heldContents(stack);
        //?} else {
        /*return Magazine.ammoBag(stack);
        *///?}
    }

    public static boolean infiniteBag(ItemStack stack) {
        //? if >=26 {
        return com.hbm.items.tool.AmmoBagItem.isInfinite(stack);
        //?} else {
        /*return Magazine.isInfiniteBag(stack);
        *///?}
    }

    /** the category NTM's armour takes a hurt by (EXPL, FIRE, PHYS, EN), or null for none */
    public static String damageCategory(DamageSource source) {
        //? if >=26 {
        var category = com.hbm.handler.resistance.DamageCategory.of(source);
        return category == null ? null : category.name();
        //?} else {
        /*return com.hbm.util.DamageResistanceHandler.typeToCategory(source);
        *///?}
    }

    /** a grenade's filling, "frag" for NTM's own, "mod:name" for another mod's */
    public static String filling(com.hbm.entity.grenade.GrenadeUniversalEntity grenade) {
        //? if >=26 {
        var id = grenade.getFilling().id();
        return id.getNamespace().equals("hbm") ? id.getPath() : id.toString();
        //?} else {
        /*return grenade.getFilling().name().toLowerCase(java.util.Locale.ROOT);
        *///?}
    }

    /** the red room's sealed brick, which opens its shaft to a corrupted round (NTM 1.1.0) */
    public static boolean shaftSeal(net.minecraft.world.level.block.state.BlockState state) {
        //? if >=26 {
        return com.hbm.blocks.generic.RedBrickBlock.isShaftSeal(state);
        //?} else {
        /*return false;
        *///?}
    }

    /** this round opens that brick: NTM does it in the round's onImpact, which nothing of the mod's may take away */
    public static boolean opensSeal(com.hbm.items.weapon.sedna.BulletConfig round, net.minecraft.world.level.block.state.BlockState state) {
        //? if >=26 {
        return round != null && round.corrupted && shaftSeal(state);
        //?} else {
        /*return false;
        *///?}
    }

    /** a mob with no body to hit by parts: MASS (NTM 1.1.0), 250 loose pieces, other ones on every client, gone at the first hurt */
    public static boolean shapeless(net.minecraft.world.entity.Entity entity) {
        //? if >=26 {
        return entity instanceof com.hbm.entity.mob.MassEntity;
        //?} else {
        /*return false;
        *///?}
    }
}
