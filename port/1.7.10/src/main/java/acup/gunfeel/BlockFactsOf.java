package acup.gunfeel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.oredict.OreDictionary;

/**
 * BlockFacts of a block and its metadata on 1.7.10, which has no block states and no tags. Core decides a block's
 * material from the same things as on 26.2, so they are given under 26.2's names:
 * <ul>
 * <li>id: the block's 26.2 name (BlockIds);</li>
 * <li>sound: its Block.SoundType constant as 26.2 names its own (soundTypeCloth "wool"), a mod's by the sounds it plays;</li>
 * <li>tags: those Materials and the bullet rules look at, from the Ore Dictionary, the block's class and its tool;</li>
 * <li>hardness, collision: the block standing alone (StateWorld); one that needs a real world counts as a full block;</li>
 * <li>blast: 1.7.10's resistance / 5, 26.2's scale.</li>
 * </ul>
 * Called once a state (BlockStates keeps the answer).
 */
public final class BlockFactsOf {
    private BlockFactsOf() {
    }

    public static BlockFacts of(BlockStates.State s) {
        Block block = s.block();
        int meta = s.meta();
        List<String> classes = new ArrayList<>();
        for (Class<?> c = block.getClass(); c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) classes.add(c.getSimpleName());
        boolean full = true;
        double volume = 1;
        List<AxisAlignedBB> boxes = StateWorld.boxes(s);
        if (boxes != null) {
            volume = 0;
            for (AxisAlignedBB b : boxes) volume += (b.maxX - b.minX) * (b.maxY - b.minY) * (b.maxZ - b.minZ);
            full = boxes.size() == 1 && cube(boxes.get(0));
        }
        float blast;
        try {
            blast = block.getExplosionResistance(null);
        } catch (RuntimeException e) {
            blast = 0F;
        }
        boolean tile;
        try {
            tile = block.hasTileEntity(meta);
        } catch (RuntimeException e) {
            tile = false;
        }
        return new BlockFacts(BlockIds.id(Block.blockRegistry.getNameForObject(block), meta), List.copyOf(classes), sound(block.stepSound),
                StateWorld.hardness(s), blast, !block.getMaterial().isToolNotRequired(), full, volume, tile, block.getRenderType() >= 0,
                tags(block, meta));
    }

    private static boolean cube(AxisAlignedBB b) {
        return b.minX == 0 && b.minY == 0 && b.minZ == 0 && b.maxX == 1 && b.maxY == 1 && b.maxZ == 1;
    }

    private static final Map<Block.SoundType, String> SOUNDS = new IdentityHashMap<Block.SoundType, String>();

    static {
        SOUNDS.put(Block.soundTypeStone, "stone");
        SOUNDS.put(Block.soundTypePiston, "stone");
        SOUNDS.put(Block.soundTypeWood, "wood");
        SOUNDS.put(Block.soundTypeGravel, "gravel");
        SOUNDS.put(Block.soundTypeGrass, "grass");
        SOUNDS.put(Block.soundTypeMetal, "metal");
        SOUNDS.put(Block.soundTypeGlass, "glass");
        SOUNDS.put(Block.soundTypeCloth, "wool");
        SOUNDS.put(Block.soundTypeSand, "sand");
        SOUNDS.put(Block.soundTypeSnow, "snow");
        SOUNDS.put(Block.soundTypeLadder, "ladder");
        SOUNDS.put(Block.soundTypeAnvil, "anvil");
    }

    // the 26.2 name of a sound type; a mod's own by the sounds it plays ("hbm:step.metalBlock": metal), else "?"
    static String sound(Block.SoundType s) {
        if (s == null) return "?";
        String known = SOUNDS.get(s);
        if (known != null) return known;
        String all;
        try {
            all = (s.getBreakSound() + " " + s.getStepResourcePath() + " " + s.func_150496_b()).toLowerCase(Locale.ROOT);
        } catch (RuntimeException e) {
            return "?";
        }
        if (all.contains("metal") || all.contains("pipe") || all.contains("anvil")) return "metal";
        if (all.contains("glass")) return "glass";
        if (all.contains("wood") || all.contains("ladder")) return "wood";
        if (all.contains("gravel")) return "gravel";
        if (all.contains("sand")) return "sand";
        if (all.contains("snow")) return "snow";
        if (all.contains("cloth") || all.contains("wool")) return "wool";
        if (all.contains("grass")) return "grass";
        if (all.contains("stone")) return "stone";
        return "?";
    }

    // the ground's tags, which the AI tells a cave from a house by (AiBlockKinds); ores: the Ore Dictionary's too (oreTag)
    private static void natural(TreeSet<String> tags, Block block) {
        if (block == Blocks.stone) tags.add("minecraft:base_stone_overworld");
        if (block == Blocks.netherrack) {
            tags.add("minecraft:base_stone_nether");
            tags.add("c:netherracks");
        }
        if (block == Blocks.dirt || block == Blocks.grass || block == Blocks.mycelium) tags.add("minecraft:dirt");
        if (block == Blocks.sand) tags.add("minecraft:sand");
        if (block == Blocks.snow || block == Blocks.snow_layer) tags.add("minecraft:snow");
        if (block == Blocks.ice || block == Blocks.packed_ice) tags.add("minecraft:ice");
        if (block == Blocks.hardened_clay || block == Blocks.stained_hardened_clay) tags.add("minecraft:terracotta");
        if (block == Blocks.gravel) tags.add("c:gravels");
        if (block == Blocks.sandstone) tags.add("c:sandstone/blocks");
        if (block == Blocks.end_stone) tags.add("c:end_stones");
        if (block == Blocks.obsidian) tags.add("c:obsidians");
        // (a lit redstone ore is a block of its own, not in the dictionary)
        if (block instanceof net.minecraft.block.BlockOre || block instanceof net.minecraft.block.BlockRedstoneOre) tags.add("c:ores");
    }

    // 26.2's tags that Materials, the bullet rules and the AI's kinds of block look at
    static TreeSet<String> tags(Block block, int meta) {
        TreeSet<String> tags = new TreeSet<String>();
        Material m = block.getMaterial();
        boolean wood = m == Material.wood;
        if (block instanceof net.minecraft.block.BlockLeavesBase && m == Material.leaves) tags.add("minecraft:leaves");
        if (block instanceof net.minecraft.block.BlockLog) tags.add("minecraft:logs");
        if (block == net.minecraft.init.Blocks.planks) tags.add("minecraft:planks");
        if (block instanceof net.minecraft.block.BlockFence && wood) tags.add("minecraft:wooden_fences");
        if (block instanceof net.minecraft.block.BlockFenceGate) tags.add("minecraft:fence_gates");
        if (block instanceof net.minecraft.block.BlockDoor && wood) tags.add("minecraft:wooden_doors");
        if (block instanceof net.minecraft.block.BlockTrapDoor && wood) tags.add("minecraft:wooden_trapdoors");
        if (block instanceof net.minecraft.block.BlockButtonWood) tags.add("minecraft:wooden_buttons");
        if (block instanceof net.minecraft.block.BlockPressurePlate && wood) tags.add("minecraft:wooden_pressure_plates");
        if (block instanceof net.minecraft.block.BlockSign) tags.add("minecraft:all_signs");
        if (block instanceof net.minecraft.block.BlockWoodSlab) tags.add("minecraft:wooden_slabs");
        if (block instanceof net.minecraft.block.BlockStairs && wood) tags.add("minecraft:wooden_stairs");
        if (block instanceof net.minecraft.block.BlockCarpet) tags.add("minecraft:wool_carpets");
        else if (m == Material.cloth && block instanceof net.minecraft.block.BlockColored) tags.add("minecraft:wool");
        if (m == Material.glass) {
            if (block instanceof net.minecraft.block.BlockPane) tags.add("c:glass_panes");
            else if (block instanceof net.minecraft.block.BlockGlass || block instanceof net.minecraft.block.BlockStainedGlass) tags.add("c:glass_blocks");
        }
        natural(tags, block);
        if (block instanceof net.minecraft.block.BlockBed) tags.add("minecraft:beds");
        if (block instanceof net.minecraft.block.BlockTrapDoor) tags.add("minecraft:trapdoors");
        if (block instanceof net.minecraft.block.BlockWorkbench) tags.add("c:workbenches");
        try {
            if ("shovel".equals(block.getHarvestTool(meta))) tags.add("minecraft:mineable/shovel");
        } catch (RuntimeException e) {
            // no tool
        }
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            int[] ids;
            try {
                ids = OreDictionary.getOreIDs(new ItemStack(item, 1, meta));
            } catch (RuntimeException e) {
                ids = new int[0];
            }
            for (int id : ids) {
                String t = oreTag(OreDictionary.getOreName(id));
                if (t != null) tags.add(t);
            }
        }
        return tags;
    }

    // an Ore Dictionary name as the 26.2 tag of the same blocks
    static String oreTag(String ore) {
        if (ore == null) return null;
        if (ore.equals("plankWood")) return "minecraft:planks";
        if (ore.equals("logWood")) return "minecraft:logs";
        if (ore.equals("slabWood")) return "minecraft:wooden_slabs";
        if (ore.equals("stairWood")) return "minecraft:wooden_stairs";
        if (ore.equals("treeLeaves")) return "minecraft:leaves";
        if (ore.startsWith("blockGlass")) return "c:glass_blocks";
        if (ore.startsWith("paneGlass")) return "c:glass_panes";
        if (ore.startsWith("ore") && ore.length() > 3 && Character.isUpperCase(ore.charAt(3))) return "c:ores";
        if (ore.startsWith("block") && ore.length() > 5 && Character.isUpperCase(ore.charAt(5)))
            return "c:storage_blocks/" + snake(ore.substring(5));
        return null;
    }

    // "RedCopper" -> "red_copper"
    static String snake(String s) {
        StringBuilder b = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) b.append('_');
                b.append(Character.toLowerCase(c));
            } else b.append(c);
        }
        return b.toString();
    }
}
