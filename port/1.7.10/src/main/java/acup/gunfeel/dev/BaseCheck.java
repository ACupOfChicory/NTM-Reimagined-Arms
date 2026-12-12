package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.mojang.authlib.GameProfile;

import acup.gunfeel.BlockFacts;
import acup.gunfeel.BlockStates;
import acup.gunfeel.CoreServices;
import acup.gunfeel.EntityBody;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityTypeTable;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.ItemTable;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

/** The base in a running server: the tables over every block and entity of the game, the level's view, the bodies. */
public final class BaseCheck {
    private static final Logger LOG = LogManager.getLogger("BaseCheck");
    private static final int Y = 200;

    private final WorldServer level;
    private final WorldView view;
    private final int x0, z0;
    private final List<String> wrong = new ArrayList<>();

    private BaseCheck(WorldServer level) {
        this.level = level;
        view = Worlds.of(level);
        x0 = level.getSpawnPoint().posX;
        z0 = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        BaseCheck c = new BaseCheck(server.worldServerForDimension(0));
        c.blocks();
        c.doors();
        c.rays();
        c.shapes();
        c.columns();
        c.entities();
        for (String w : c.wrong) LOG.error("wrong: {}", w);
        if (!c.wrong.isEmpty()) throw new AssertionError(c.wrong.size() + " wrong");
    }

    private void is(String what, Object want, Object got) {
        if (!want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }

    private void near(String what, double want, double got) {
        if (!(Math.abs(want - got) < 1e-5)) wrong.add(what + ": " + got + ", not " + want);
    }

    private void blocks() {
        BlockTable table = CoreServices.load(BlockTable.class, null);
        int states = 0, full = 0, machines = 0;
        Map<String, Integer> sounds = new TreeMap<>(), unknown = new TreeMap<>(), alone = new TreeMap<>();
        is("air", 0, BlockStates.number(Blocks.air, 0));
        is("air is air", true, table.air(0));
        for (Object o : Block.blockRegistry) {
            Block b = (Block) o;
            for (int meta = 0; meta < 16; meta++) {
                int n = BlockStates.number(b, meta);
                if (BlockStates.block(n) != b || BlockStates.meta(n) != meta || BlockStates.number(b, meta) != n) wrong.add("number of " + b + "/" + meta);
                BlockFacts f = table.facts(n);
                states++;
                if (f.fullCollision()) full++;
                if (BlockStates.needsWorld(n)) alone.merge(f.id() + " " + b.getClass().getSimpleName(), 1, Integer::sum);
                if (table.machineOrPartial(n)) machines++;
                sounds.merge(f.sound(), 1, Integer::sum);
                if (f.sound().equals("?")) unknown.merge(f.id(), 1, Integer::sum);
                table.climbable(n);
                table.fluidKind(n);
                table.doorState(n);
            }
        }
        LOG.info("{} states, {} full cubes, {} machines or partial; sounds {}; unknown sound: {}", states, full, machines, sounds, unknown.keySet());
        LOG.info("{} blocks give no shape without a real world (taken as full): {}", alone.size(), alone);
        is("stone", "minecraft:stone", table.facts(BlockStates.number(Blocks.stone, 0)).id());
        is("stone full", true, table.fullCollision(BlockStates.number(Blocks.stone, 0)));
        is("ladder climbable", true, table.climbable(BlockStates.number(Blocks.ladder, 2)));
        is("water", BlockTable.WATER_FLUID, table.fluidKind(BlockStates.number(Blocks.water, 0)));
        is("lava", BlockTable.OTHER_FLUID, table.fluidKind(BlockStates.number(Blocks.lava, 0)));
        is("open gate", BlockTable.GATE | BlockTable.BY_HAND | BlockTable.OPEN, table.doorState(BlockStates.number(Blocks.fence_gate, 4)));
        Block ntmDoor = Block.getBlockFromName("hbm:tile.door_metal"), ntmHatch = Block.getBlockFromName("hbm:tile.trapdoor_steel");
        is("NTM's door", BlockTable.DOOR | BlockTable.BY_HAND, table.doorState(BlockStates.number(ntmDoor, 0)));
        is("NTM's open door", BlockTable.DOOR | BlockTable.BY_HAND | BlockTable.OPEN, table.doorState(BlockStates.number(ntmDoor, 4)));
        is("iron door", BlockTable.DOOR, table.doorState(BlockStates.number(Blocks.iron_door, 0)));
        is("NTM's trapdoor", BlockTable.HATCH | BlockTable.BY_HAND, table.doorState(BlockStates.number(ntmHatch, 0)));
        tagged(table, Blocks.stone, "minecraft:base_stone_overworld", true);
        tagged(table, Blocks.stonebrick, "minecraft:base_stone_overworld", false);
        tagged(table, Blocks.grass, "minecraft:dirt", true);
        tagged(table, Blocks.sand, "minecraft:sand", true);
        tagged(table, Blocks.iron_ore, "c:ores", true);
        tagged(table, Blocks.lit_redstone_ore, "c:ores", true);
        tagged(table, Block.getBlockFromName("hbm:tile.ore_uranium"), "c:ores", true);
        tagged(table, Blocks.iron_block, "c:ores", false);
        tagged(table, Blocks.bed, "minecraft:beds", true);
        is("wool key", "minecraft:wool[meta=14]", table.key(BlockStates.number(Blocks.wool, 14)));
        is("slab volume", 0.5, table.facts(BlockStates.number(Blocks.stone_slab, 0)).collisionVolume());
        is("pane partial", false, table.fullCollision(BlockStates.number(Blocks.glass_pane, 0)));
        is("stairs partial", true, table.machineOrPartial(BlockStates.number(Blocks.oak_stairs, 0)));
        ItemTable items = CoreServices.load(ItemTable.class, null);
        is("no item", "minecraft:air", items.name(0));
    }

    // rays over full cubes: the same block, face and place as the game's own ray
    private void tagged(BlockTable table, Block b, String tag, boolean want) {
        is(tag + " of " + Block.blockRegistry.getNameForObject(b), want, table.facts(BlockStates.number(b, 0)).tags().contains(tag));
    }

    // NTM's door opened as a bot opens it: both halves say so to the game, the lower one to core
    private void doors() {
        int x = x0 + 4, z = z0 + 4;
        Block door = Block.getBlockFromName("hbm:tile.door_metal");
        BlockTable table = CoreServices.load(BlockTable.class, null);
        for (int half = 0; half < 2; half++) {
            level.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
            level.setBlock(x, Y, z, door, 0, 2);
            level.setBlock(x, Y + 1, z, door, 8, 2);
            CoreServices.load(acup.gunfeel.host.WorldEdit.class, null).openDoor(level, null, x, Y + half, z, view.state(x, Y + half, z), BlockTable.DOOR);
            is("NTM's door opened by half " + half, BlockTable.DOOR | BlockTable.BY_HAND | BlockTable.OPEN, table.doorState(view.state(x, Y, z)));
            for (int y = 1; y >= -1; y--) level.setBlock(x, Y + y, z, Blocks.air, 0, 2);
        }
    }

    private void rays() {
        Random r = new Random(5);
        List<int[]> put = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            int[] p = {x0 + r.nextInt(12), Y + r.nextInt(12), z0 + r.nextInt(12)};
            level.setBlock(p[0], p[1], p[2], Blocks.stone, 0, 2);
            put.add(p);
        }
        RayHit hit = new RayHit();
        int hits = 0, rays = 4000;
        for (int i = 0; i < rays; i++) {
            double[] a = outside(r), b = outside(r);
            MovingObjectPosition game = level.func_147447_a(Vec3.createVectorHelper(a[0], a[1], a[2]), Vec3.createVectorHelper(b[0], b[1], b[2]), false, true, false);
            boolean ours = view.clip(a[0], a[1], a[2], b[0], b[1], b[2], WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit);
            if (ours != (game != null)) {
                wrong.add("ray " + i + ": " + ours + ", the game " + game);
                continue;
            }
            if (!ours) continue;
            hits++;
            double off = Math.abs(hit.x - game.hitVec.xCoord) + Math.abs(hit.y - game.hitVec.yCoord) + Math.abs(hit.z - game.hitVec.zCoord);
            if (hit.bx != game.blockX || hit.by != game.blockY || hit.bz != game.blockZ || hit.face != game.sideHit || off > 1e-6)
                wrong.add("ray " + i + ": block " + hit.bx + " " + hit.by + " " + hit.bz + " face " + hit.face + " off " + off + ", the game " + game);
        }
        LOG.info("{} rays, {} hits as the game's", rays, hits);
        if (hits < rays / 20) wrong.add("too few hits to tell: " + hits);
        for (int[] p : put) level.setBlock(p[0], p[1], p[2], Blocks.air, 0, 2);
    }

    // on a side of the field of stones, none of them around it
    private double[] outside(Random r) {
        double[] p = {x0 + r.nextDouble() * 12, Y + r.nextDouble() * 12, z0 + r.nextDouble() * 12};
        int axis = r.nextInt(3);
        double base = axis == 0 ? x0 : axis == 1 ? Y : z0;
        p[axis] = r.nextBoolean() ? base - 1.5 : base + 13.5;
        return p;
    }

    private void shapes() {
        int x = x0 + 4, z = z0 + 4;
        RayHit hit = new RayHit();
        double[] boxes = new double[60];
        level.setBlock(x, Y, z, Blocks.stone_slab, 0, 2);
        is("slab boxes", 1, view.boxes(x, Y, z, WorldView.COLLIDER, null, boxes));
        near("slab top", 0.5, boxes[4]);
        is("room asked for", -1, view.boxes(x, Y, z, WorldView.COLLIDER, null, new double[0]));
        is("down on the slab", true, view.clip(x + 0.5, Y + 3, z + 0.5, x + 0.5, Y - 1, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        near("slab height", Y + 0.5, hit.y);
        is("its face", 1, hit.face);
        is("over the slab", false, view.clip(x - 1, Y + 0.7, z + 0.5, x + 2, Y + 0.7, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        is("from within", true, view.clip(x + 0.5, Y + 0.2, z + 0.5, x + 3, Y + 0.2, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        is("inside", true, hit.inside);
        is("free over it", true, view.free(null, x + 0.2, Y + 0.5, z + 0.2, x + 0.8, Y + 1, z + 0.8));
        is("not free in it", false, view.free(null, x + 0.2, Y + 0.4, z + 0.2, x + 0.8, Y + 1, z + 0.8));
        level.setBlock(x, Y, z, Blocks.glass, 0, 2);
        is("glass seen through", false, view.clip(x - 1, Y + 0.5, z + 0.5, x + 2, Y + 0.5, z + 0.5, WorldView.VISUAL, WorldView.FLUID_NONE, null, hit));
        is("glass stands", true, view.clip(x - 1, Y + 0.5, z + 0.5, x + 2, Y + 0.5, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        is("glass outline", true, view.clip(x - 1, Y + 0.5, z + 0.5, x + 2, Y + 0.5, z + 0.5, WorldView.OUTLINE, WorldView.FLUID_NONE, null, hit));
        near("its side", x, hit.x);
        level.setBlock(x, Y, z, Blocks.water, 0, 2);
        is("water passed", false, view.clip(x + 0.5, Y + 3, z + 0.5, x + 0.5, Y - 1, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        is("water met", true, view.clip(x + 0.5, Y + 3, z + 0.5, x + 0.5, Y - 1, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_WATER, null, hit));
        near("water's top", Y + 8 / 9.0, hit.y);
        is("water's collision empty", true, view.collisionEmpty(view.state(x, Y, z), x, Y, z));
        level.setBlock(x, Y, z, Blocks.air, 0, 2);
        // farther than the game's own ray goes: 200 blocks
        level.setBlock(x, Y + 40, z, Blocks.stone, 0, 2);
        is("a long ray", true, view.clip(x + 0.5 - 300, Y + 40.5, z + 0.5, x + 10.5, Y + 40.5, z + 0.5, WorldView.COLLIDER, WorldView.FLUID_NONE, null, hit));
        is("its block", x, hit.bx);
        level.setBlock(x, Y + 40, z, Blocks.air, 0, 2);
    }

    private void columns() {
        int x = x0 + 2, z = z0 + 2;
        level.setBlock(x, Y, z, Blocks.stone, 0, 2);
        level.setBlock(x, Y + 1, z, Blocks.leaves, 4, 2);
        level.setBlock(x, Y + 2, z, Blocks.web, 0, 2); // stops no one, stands anywhere
        is("surface", Y + 3, view.height(x, z, WorldView.HEIGHT_WORLD_SURFACE));
        is("motion blocking", Y + 2, view.height(x, z, WorldView.HEIGHT_MOTION_BLOCKING));
        is("without leaves", Y + 1, view.height(x, z, WorldView.HEIGHT_MOTION_BLOCKING_NO_LEAVES));
        for (int i = 2; i >= 0; i--) level.setBlock(x, Y + i, z, Blocks.air, 0, 2);
        is("chunk there", true, view.hasChunk(x >> 4, z >> 4));
        is("chunk not there", false, view.hasChunk(100000, 100000));
        is("tick", level.getTotalWorldTime(), view.gameTime());
        is("one view a level", true, Worlds.of(level) == view);
    }

    private void entities() {
        EntityTypeTable types = CoreServices.load(EntityTypeTable.class, EntityTypeTable.MISSING);
        EntityView view = Worlds.entities(level);
        double x = x0 + 8.5, z = z0 + 8.5;
        EntityZombie zombie = new EntityZombie(level);
        zombie.setPosition(x, Y, z);
        zombie.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
        zombie.setCurrentItemOrArmor(4, new ItemStack(Items.iron_helmet));
        level.spawnEntityInWorld(zombie);
        Body b = EntityBody.of(zombie);
        double[] v = new double[6];
        is("one body", true, b == EntityBody.of(zombie) && EntityBody.entity(b) == zombie);
        is("by id", true, view.byId(zombie.getEntityId()) == b);
        is("zombie", "minecraft:zombie", types.name(b.typeNumber()));
        is("undead", true, types.tagged(b.typeNumber(), "minecraft:undead"));
        near("feet", Y, b.y());
        b.typeBox(v);
        near("box top", Y + zombie.height, v[4]);
        ItemTable items = CoreServices.load(ItemTable.class, ItemTable.MISSING);
        is("sword", "minecraft:iron_sword", items.name(b.held(Body.MAIN_HAND)));
        is("off hand", 0, b.held(Body.OFF_HAND));
        is("helmet", "minecraft:iron_helmet", items.name(b.worn(Body.HEAD)));
        is("no boots", 0, b.worn(Body.FEET));
        zombie.rotationYawHead = zombie.rotationYaw = 0;
        zombie.rotationPitch = 0;
        b.look(v);
        near("looks south", 1, v[2]);
        Vec3 game = zombie.getLook(1F);
        b.view(1F, v);
        near("as the game", 0, Math.abs(game.xCoord - v[0]) + Math.abs(game.yCoord - v[1]) + Math.abs(game.zCoord - v[2]));
        ((EntityBody) b).tag("check", true);
        Body[] out = new Body[64];
        is("tagged", 1, view.tagged("check", out));
        is("room asked for", -1, view.tagged("check", new Body[0]));
        ((EntityBody) b).tag("check", false);
        is("untagged", 0, view.tagged("check", out));
        is("near", 1, view.near(EntityView.MOB, x - 1, Y - 1, z - 1, x + 1, Y + 3, z + 1, out));
        EntityArrow arrow = new EntityArrow(level, zombie, 1F);
        arrow.setPosition(x, Y + 1, z);
        level.spawnEntityInWorld(arrow);
        is("the arrow near", 1, view.near(EntityView.PROJECTILE, x - 1, Y - 1, z - 1, x + 1, Y + 3, z + 1, out));
        is("its owner", true, out[0].owner() == b);
        EntitySkeleton skeleton = new EntitySkeleton(level);
        int plain = EntityBody.of(skeleton).typeNumber();
        EntitySkeleton wither = new EntitySkeleton(level);
        wither.setSkeletonType(1);
        is("skeleton", "minecraft:skeleton", types.name(plain));
        is("wither skeleton", "minecraft:wither_skeleton", types.name(EntityBody.of(wither).typeNumber()));
        arrow.setDead();
        zombie.setDead();
        is("removed", true, b.removed());

        FakePlayer p = new FakePlayer(level, new GameProfile(new UUID(1, 2), "check"));
        p.setPosition(x, Y, z);
        Body pb = EntityBody.of(p);
        is("player", "minecraft:player", types.name(pb.typeNumber()));
        is("its name", "check", pb.profileName());
        near("its feet", Y, pb.y());
        near("its eyes", 1.62F, pb.eyeHeight());
        p.setSneaking(true);
        near("sneaking", 1.54F, pb.eyeHeight());
        is("crouching", true, pb.crouching());

        // every entity of the game has a name, and a body where it can be made
        int made = 0;
        Map<String, String> names = new TreeMap<>();
        for (Object o : EntityList.stringToClassMapping.keySet()) {
            Entity e = null;
            try {
                e = EntityList.createEntityByName((String) o, level);
            } catch (RuntimeException ex) {
                // not one to be made so
            }
            if (e == null) continue;
            made++;
            Body eb = EntityBody.of(e);
            String name = types.name(eb.typeNumber());
            if (!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) wrong.add("the name of " + o + ": " + name);
            if (!name.startsWith("hbm:")) names.put((String) o, name);
            if (eb.living()) {
                eb.speed();
                eb.held(0);
                eb.team();
            }
            eb.eyeHeight();
            eb.random().nextInt(3);
            eb.owner();
        }
        LOG.info("{} entities made; names {}", made, names);
    }
}
