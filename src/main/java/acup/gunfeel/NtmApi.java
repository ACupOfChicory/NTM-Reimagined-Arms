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
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunAnimationActions;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * NTM's members that are not the same in NTM NEXT 1.0.5 (26.2) and Decentralized Edition (1.21.1), each in one place
 * for all the shared code, as McApi is for Minecraft's. A class that only has another name is a line of renames.txt.
 */
public final class NtmApi {
    private NtmApi() {
    }

    public static Receiver[] receivers(GunConfig config, ItemStack stack) {
        //? if >=26 {
        return config.getReceivers(stack).toArray(new Receiver[0]);
        //?} else {
        /*return config.getReceivers(stack);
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
}
