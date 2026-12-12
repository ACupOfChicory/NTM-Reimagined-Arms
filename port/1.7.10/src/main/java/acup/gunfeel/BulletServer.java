package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.blocks.generic.BlockModDoor;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.fire.StickyFuel;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BulletBlocks;
import acup.gunfeel.host.ShotEffects;
import acup.gunfeel.host.WorldEdit;
import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;

/**
 * Server side of BulletRules: blocks bullets break, a bullet's path through blocks, and what a creature hit or killed by
 * one gives off (26.2: BulletServer, the same decisions of core's).
 */
public final class BulletServer {
    private BulletServer() {
    }

    // what bullets did to blocks not broken yet (core: BlockWear); the cracks and what is gone are the game's
    private static final BulletServerBase BLOCKS = new BulletServerBase();
    private static final BulletEffectsBase EFFECTS = new BulletEffectsBase();

    /** dev: every block as if no bullet had hit it yet */
    public static void forgetWear() {
        BLOCKS.forgetWear();
    }

    /** dev: the wear as it is now, and back to it */
    public static Object wearNow() {
        return BLOCKS.wearNow();
    }

    public static void wearBack(Object was) {
        BLOCKS.wearBack(was);
    }

    public static void tick() {
        BLOCKS.tick();
    }

    /** the share of a bullet's damage left at that point of its path in water: all of it, until the water is ported */
    static float water(EntityBulletBaseMK4 bullet, Vec3 at) {
        return 1F;
    }

    /** where a shooter's bullet is fired from, for the path's start on its first tick */
    public static Vec3 eyes(EntityLivingBase shooter) {
        return Vec3.createVectorHelper(shooter.posX, shooter.posY + shooter.getEyeHeight(), shooter.posZ);
    }

    /** one of NTM's old bullets hit this block, as blockHit; it has no BulletConfig: its damage and who fired it are given */
    public static int blockHit(Entity bullet, @Nullable Entity owner, float damage, BlockHit hit) {
        return blockHit(bullet.worldObj, bullet.getEntityId(), owner, damage, hit);
    }

    /** the same for a shot with no entity of its own (a turret's or a Tesla coil's beam): id only for the test log */
    public static int blockHit(World world, int id, @Nullable Entity owner, float damage, BlockHit hit) {
        if (!(world instanceof WorldServer level)) return 0;
        BlockAt pos = hit.pos;
        return BLOCKS.blockHit(level, Worlds.of(level), pos, pos.x(), pos.y(), pos.z(), null, id, Reads.body(owner), damage, hit);
    }

    /** the bullet hit this block: 0 = nothing happened, 1 = it broke and the bullet stops, 2 = it broke and the bullet flies on */
    public static int blockHit(EntityBulletBaseMK4 bullet, BlockHit hit) {
        if (!(bullet.worldObj instanceof WorldServer level)) return 0;
        BlockAt pos = hit.pos;
        return BLOCKS.blockHit(level, Worlds.of(level), pos, pos.x(), pos.y(), pos.z(), bullet, 0, null, 0F, hit);
    }

    /**
     * NTM's ricochet sound (MixinRicochetSound): off a block whose hit sound is steel (bullet rules) our steel ricochet
     * where the bullet hit instead, and true; else false (NTM's own plays)
     */
    public static boolean ricochetSound(World level, MovingObjectPosition mop) {
        BlockHit hit = BlockHit.of(mop);
        if (hit == null || level.isRemote) return false;
        BlockAt pos = hit.pos;
        Vec3 at = hit.hitVec;
        return EFFECTS.ricochetSound(level, Worlds.of(level), true, pos, pos.x(), pos.y(), pos.z(), at.xCoord, at.yCoord, at.zCoord);
    }

    /** a shot without an MK4 bullet (an NTM beam) pierced this block or flew through it: worn as by a bullet of that damage */
    static void wearBy(World world, int id, @Nullable Entity owner, float damage, BlockHit hit) {
        if (!(world instanceof WorldServer level)) return;
        BlockAt pos = hit.pos;
        BLOCKS.wearBy(level, Worlds.of(level), pos, pos.x(), pos.y(), pos.z(), null, id, Reads.body(owner), damage, hit);
    }

    /** the bullet flew through a block it always flies through ("through"): counts as a hit on it */
    public static void passed(EntityBulletBaseMK4 bullet, BlockHit hit) {
        // a flamethrower's stream wears no block
        if (!(bullet.worldObj instanceof WorldServer level) || StickyFuel.stream(bullet.config)) return;
        BlockAt pos = hit.pos;
        BLOCKS.passed(level, Worlds.of(level), pos, pos.x(), pos.y(), pos.z(), bullet, 0, null, 0F, hit);
    }

    /**
     * The bullet's path this tick through blocks, piercing them while it has the damage: each one pierced takes its share
     * of the damage (and counts towards breaking it). {@code paid}: blocks it already pierced. The first block that stops
     * it, else a miss at {@code to}. The walk's decisions are core's (PierceWalk).
     */
    public static BlockHit clip(EntityBulletBaseMK4 bullet, World level, Vec3 from, Vec3 to, PaidBlocks paid) {
        Consumer<BlockHit> through = hit -> passed(bullet, hit);
        PierceSteps steps = PierceSteps.of(bullet);
        steps.start(from);
        // an explosive bullet goes off on the first block it meets, never pierces
        if (bullet.config != null && bullet.config.onImpact != null)
            return stop(bullet, level, BeamLasers.clip(level, bullet.config, from, to, through), "explosive", Float.NaN);
        return PierceWalk.clip(new Way(bullet, level, from, to, through), new Shot(bullet, level, steps), from.xCoord, from.yCoord, from.zCoord,
                to.xCoord, to.yCoord, to.zCoord, paid);
    }

    /** the blocks on the bullet's way this tick (PierceWalk.Way): BeamLasers' and PassableClip's */
    private record Way(EntityBulletBaseMK4 bullet, World level, Vec3 from, Vec3 to, Consumer<BlockHit> through) implements PierceWalk.Way<BlockHit> {
        @Override
        public BlockHit first(double ax, double ay, double az, double tx, double ty, double tz) {
            return BeamLasers.clip(level, bullet.config, Vec3.createVectorHelper(ax, ay, az), to, through);
        }

        @Override public boolean miss(BlockHit hit) { return hit.miss(); }
        @Override public double x(BlockHit hit) { return hit.hitVec.xCoord; }
        @Override public double y(BlockHit hit) { return hit.hitVec.yCoord; }
        @Override public double z(BlockHit hit) { return hit.hitVec.zCoord; }
        @Override public long pos(BlockHit hit) { return hit.pos.packed(); }
        @Override public boolean once(BlockHit hit) { return PassableClip.paidOnce(hit); }

        @Override
        public @Nullable BlockHit exit(BlockHit hit, double dx, double dy, double dz) {
            return PassableClip.exit(level, hit, Vec3.createVectorHelper(dx, dy, dz));
        }

        @Override public float water(BlockHit hit) { return BulletServer.water(bullet, hit.hitVec); }
        @Override public BlockHit missAt(BlockHit last) { return BlockHit.miss(to, last.sideHit); }
        @Override public BlockHit missUp() { return BlockHit.miss(to, 1); }
    }

    /** the bullet on its way (PierceWalk.Shot): its damage, its tick's blocks (PierceSteps), the wear and the test log */
    private record Shot(EntityBulletBaseMK4 bullet, World level, PierceSteps steps) implements PierceWalk.Shot<BlockHit> {
        @Override
        public float damage() {
            return bullet.damage;
        }

        @Override
        public double spent() {
            return steps.penetration.spent();
        }

        @Override
        public float left(BlockHit in, BlockHit out, float damage) {
            return PassableClip.pierced(level, in, out, damage, bullet.config, steps.penetration);
        }

        @Override
        public void pierce(BlockHit in, BlockHit out, float left, float k, double spentBefore) {
            BlockAt pos = in.pos;
            if (TestLog.server) TestLog.s(bullet.getEntityId(), "block", "block", WorldLog.block(level, pos), "pos", pos, "at", in.hitVec,
                    "material", WorldLog.material(level, in), "result", "pierce", "damage", bullet.damage, "left", left,
                    "path", in.hitVec.distanceTo(out.hitVec));
            if (level instanceof WorldServer server) {
                int state = WorldLog.state(level, pos);
                BulletRuleText.Break rule = BulletRules.breakRule(state);
                if (rule != null && rule.mode() != 0) BLOCKS.wearShot(server, Worlds.of(server), bullet, pos, pos.x(), pos.y(), pos.z(), state, rule, k);
            }
            steps.pierced(in, out, bullet.damage, spentBefore);
            bullet.damage = left;
        }

        @Override
        public BlockHit stop(BlockHit hit, @Nullable BlockHit out, String why) {
            return BulletServer.stop(bullet, level, hit, why, out == null ? Float.NaN : (float) hit.hitVec.distanceTo(out.hitVec));
        }
    }

    // the test log: the bullet stops at this block (NTM's onImpact takes it from here: a ricochet, a break rule)
    private static BlockHit stop(EntityBulletBaseMK4 bullet, World level, BlockHit hit, String why, float path) {
        if (!TestLog.server || level.isRemote || hit.miss()) return hit;
        int id = bullet.getEntityId();
        BlockStates.State block = WorldLog.block(level, hit.pos);
        TestLog.s(id, "block", "block", block, "pos", hit.pos, "at", hit.hitVec, "material", WorldLog.material(level, hit), "result", "stop", "why", why,
                "damage", bullet.damage, "path", Float.isNaN(path) ? null : path);
        TestLog.s(id, "end", "by", "block", "block", block, "pos", hit.pos, "at", hit.hitVec);
        return hit;
    }

    /** a block's crack as 1.7.10 names the particle */
    private static String crack(int state) {
        return "blockcrack_" + Block.getIdFromBlock(BlockStates.block(state)) + "_" + BlockStates.meta(state);
    }

    /** 1.7.10's name of a vanilla sound or particle is without its "minecraft:" */
    private static String plain(String name) {
        return name.startsWith("minecraft:") ? name.substring(10) : name;
    }

    /** 1.7.10's world writes and bullet block reads. */
    public static final class Reads implements WorldEdit, BulletBlocks, ShotEffects {
        private static final Map<String, Integer> PARSED = new HashMap<>();

        private static @Nullable Body body(@Nullable Entity owner) {
            return owner == null ? null : EntityBody.of(owner);
        }

        @Override public BulletRuleText.@Nullable Break rule(int state) { return BulletRules.breakRule(state); }
        @Override public float water(Object bullet, Object hit) { return BulletServer.water((EntityBulletBaseMK4) bullet, ((BlockHit) hit).hitVec); }

        @Override
        public BulletServerBase.Shooter shooter(Object shot) {
            EntityBulletBaseMK4 bullet = (EntityBulletBaseMK4) shot;
            return new BulletServerBase.Shooter(bullet.getEntityId(), body(bullet.getThrower()), bullet.damage);
        }

        @Override public int shotId(Object bullet) { return ((EntityBulletBaseMK4) bullet).getEntityId(); }
        @Override public Object location(Object hit) { return ((BlockHit) hit).hitVec; }
        // a machine's blocks are the machine's own on 1.7.10 (Cells)
        @Override public int ruleState(Object level, Object pos, int state) { return state; }
        @Override public String material(Object level, Object pos) { return WorldLog.material((World) level, (BlockAt) pos); }

        // "block": the hit block's crack; "block:<id>" that block's; else a particle's name
        @Override
        public @Nullable Object particle(String name, int hitState) {
            if (name.equalsIgnoreCase("block")) return hitState < 0 ? null : crack(hitState);
            if (!name.startsWith("block:")) return plain(name);
            int state = parse(name.substring(6));
            return state < 0 ? null : crack(state);
        }

        @Override public @Nullable Body owner(Object bullet) { return body(((EntityBulletBaseMK4) bullet).getThrower()); }

        @Override
        public void particles(Object level, Object particle, double x, double y, double z, int count) {
            ((WorldServer) level).func_147487_a((String) particle, x, y, z, count, 0.1, 0.1, 0.1, 0.05);
        }

        @Override public @Nullable Object sound(String name) { return name.isEmpty() ? null : plain(name); }

        @Override
        public void playAll(Object level, Object sound, double x, double y, double z, float volume, float pitch) {
            ((World) level).playSoundEffect(x, y, z, (String) sound, volume, pitch);
        }

        @Override
        public void playTo(Body player, Object sound, double x, double y, double z, float volume, float pitch, long seed) {
            EntityPlayerMP to = (EntityPlayerMP) EntityBody.entity(player);
            if (to.playerNetServerHandler != null) to.playerNetServerHandler.sendPacket(new S29PacketSoundEffect((String) sound, x, y, z, volume, pitch));
        }

        @Override public Object ricochetSteel() { return "ntmgunfeel:bullet.ricochet.steel"; }

        @Override
        public void cracks(Object level, int breaker, Object pos, int stage) {
            BlockAt p = (BlockAt) pos;
            ((World) level).destroyBlockInWorldPartially(breaker, p.x(), p.y(), p.z(), stage);
        }

        @Override
        public void destroy(Object level, Object pos, boolean drop, @Nullable Body by) {
            BlockAt p = (BlockAt) pos;
            ((World) level).func_147480_a(p.x(), p.y(), p.z(), drop);
        }

        @Override
        public void set(Object level, Object pos, int state, int flags) {
            BlockAt p = (BlockAt) pos;
            ((World) level).setBlock(p.x(), p.y(), p.z(), BlockStates.block(state), BlockStates.meta(state), flags);
        }

        @Override
        public void openDoor(Object world, Body by, int x, int y, int z, int state, int kind) {
            World level = (World) world;
            Block b = BlockStates.block(state);
            if (kind == BlockTable.DOOR) {
                if (b instanceof BlockModDoor ntm) ntm.func_150014_a(level, x, y, z, true);
                else ((BlockDoor) b).func_150014_a(level, x, y, z, true);
            } else if (kind == BlockTable.HATCH) {
                ((BlockTrapDoor) b).func_150120_a(level, x, y, z, true);
            } else {
                level.setBlockMetadataWithNotify(x, y, z, BlockStates.meta(state) | 4, 2);
                level.playAuxSFXAtEntity(null, 1003, x, y, z, 0);
            }
        }

        @Override
        public int mayBreak(Object world, @Nullable Body by, Object pos, int state) {
            WorldServer level = (WorldServer) world;
            BlockAt p = (BlockAt) pos;
            if (by != null && EntityBody.entity(by) instanceof EntityPlayerMP player) {
                if (!player.capabilities.allowEdit) return PROTECTED;
                BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(p.x(), p.y(), p.z(), level, BlockStates.block(state), BlockStates.meta(state), player);
                return MinecraftForge.EVENT_BUS.post(event) ? PROTECTED : ALLOW;
            }
            return level.getGameRules().getGameRuleBooleanValue("mobGriefing") ? ALLOW : NO_MOB_GRIEFING;
        }

        @Override public int parseState(Object world, String text) { return parse(text); }

        // "id" or "id:meta", the id with NTM's "tile." or without; -1: no such block
        private static int parse(String text) {
            Integer known = PARSED.get(text);
            if (known != null) return known;
            String id = text;
            int meta = 0, last = text.lastIndexOf(':');
            if (last > 0 && text.indexOf(':') != last) {
                try {
                    meta = Integer.parseInt(text.substring(last + 1)) & 15;
                    id = text.substring(0, last);
                } catch (NumberFormatException e) {
                    // the whole text is the id
                }
            }
            Object b = Block.blockRegistry.containsKey(id) ? Block.blockRegistry.getObject(id) : null;
            int c = id.indexOf(':');
            if (b == null && c > 0) {
                String tile = id.substring(0, c + 1) + "tile." + id.substring(c + 1);
                if (Block.blockRegistry.containsKey(tile)) b = Block.blockRegistry.getObject(tile);
            }
            int out = b == null ? -1 : BlockStates.number((Block) b, meta);
            if (b == null) GunFeel.LOGGER.warn("Bullet rules: bad replace block {}", text);
            PARSED.put(text, out);
            return out;
        }

        @Override public Object blockToken(int state) { return BlockStates.block(state); }

        @Override
        public boolean gone(Object world, long pos, Object token) {
            World level = (World) world;
            int x = PosLong.blockX(pos), y = PosLong.blockY(pos), z = PosLong.blockZ(pos);
            return !level.blockExists(x, y, z) || level.getBlock(x, y, z) != token;
        }

        @Override public long time(Object level) { return ((World) level).getTotalWorldTime(); }
        @Override public Object position(long pos) { return new BlockAt(PosLong.blockX(pos), PosLong.blockY(pos), PosLong.blockZ(pos)); }
        @Override public Object stateObject(int state) { return BlockStates.state(state); }
    }

    /**
     * a bullet hit a creature (alive before the hit): its "entity" or, when it died, "kill" effect. {@code damage} and
     * {@code health}: the bullet's damage and the creature's health before the hit (NaN: not a living one), for the test log
     */
    public static void entityHit(EntityBulletBaseMK4 bullet, Entity target, @Nullable Vec3 at, boolean wasAlive, float damage, float health) {
        if (TestLog.server) {
            float now = target instanceof EntityLivingBase l ? l.getHealth() : Float.NaN;
            TestLog.s(bullet.getEntityId(), "end", "by", "entity", "entity", new EntityTypeNames().name(EntityBody.typeNumber(target)), "at", at, "killed",
                    wasAlive && !target.isEntityAlive(), "damage", damage, "head", HeadHeight.head(HEAD, bullet, target, at),
                    "health", health, "after", now, "took", health - now, "left", bullet.damage, "flies", !bullet.isDead);
        }
        if (!(bullet.worldObj instanceof WorldServer level) || !wasAlive) return;
        EFFECTS.entityHit(level, Worlds.of(level), true, bullet, EntityBody.of(target), at != null, at == null ? 0 : at.xCoord,
                at == null ? 0 : at.yCoord, at == null ? 0 : at.zCoord, wasAlive);
    }

    // NTM's headshot test (BulletConfig.LAMBDA_STANDARD_ENTITY_HIT): the hit point in the top two head heights
    private static final HeadHeight.Staff HEAD = new HeadHeight.Staff() {
        @Override public boolean living(Object target) { return target instanceof EntityLivingBase; }
        @Override public Object config(Object bullet) { return ((EntityBulletBaseMK4) bullet).config; }
        @Override public float multiplier(Object config) { return ((BulletConfig) config).headshotMult; }
        @Override public boolean preciseApplied(Object bullet, Object target, Object at) { return false; }
        @Override public boolean preciseHead() { return false; }
        @Override public double atY(Object at) { return ((Vec3) at).yCoord; }
        @Override public double y(Object target) { return ((EntityLivingBase) target).posY; }
        @Override public float height(Object target) { return ((EntityLivingBase) target).height; }
        @Override public float eyes(Object target) { return ((EntityLivingBase) target).getEyeHeight(); }
    };

    /** the test log: how worn the shooter's gun is (worn / durability) and NTM's factor on its damage by that */
    public static String wearText(@Nullable EntityLivingBase owner) {
        ItemStack stack = owner == null ? null : owner.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun)) return "-";
        return AmmoStats.wearText(ItemGunBaseNT.getWear(stack, 0), gun.getConfig(stack, 0).getDurability(stack));
    }

    /** the test log: what the shooter holds */
    public static String gunName(@Nullable EntityLivingBase owner) {
        ItemStack stack = owner == null ? null : owner.getHeldItem();
        return stack == null ? "-" : ItemNames.canonical(net.minecraft.item.Item.itemRegistry.getNameForObject(stack.getItem()));
    }
}
