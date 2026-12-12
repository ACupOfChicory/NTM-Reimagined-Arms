package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.mixins.early.DiggingFXAccess;
import acup.gunfeel.mixins.early.EntityFXAccess;
import acup.gunfeel.mixins.early.SoundEventAccess;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// Client side of BulletRules, from the bullets Tracers flies: what a block hit gives off, a bullet whizzing past the
// player, and the sound a bullet makes in flight. 1.7.10: a block's state is its number (BlockStates), a particle its
// name, a sound its id.
public final class BulletFx {
    private BulletFx() {
    }

    // a sound the game has, else null (1.7.10 says so in the log at every play)
    private static @Nullable String event(String id) {
        return sounds().getSound(new ResourceLocation(id)) == null ? null : id;
    }

    private static SoundHandler sounds() {
        return Minecraft.getMinecraft().getSoundHandler();
    }

    // the level's generator as core's: one wrapper while the generator is the same (no new one a hit, a bit or a whizz)
    private static @Nullable Random lastSource;
    private static @Nullable GameRandom lastRandom;

    private static GameRandom rand(Random r) {
        if (r != lastSource || lastRandom == null) {
            lastSource = r;
            lastRandom = GameRandoms.of(r);
        }
        return lastRandom;
    }

    // the render thread's scratch: where a sound is set, a pass's nearest point and distance;
    // each its own, so none overwrites another before its last read (hit velocities: BulletHitSteps)
    private static final double[] PLACE = new double[3], PASS = new double[4];

    // sound families (BulletFxBase.family): how many `x.f1`, `x.f2`… the sounds have for x
    private static String familyOf(String id, Random r) {
        int n = 0;
        while (n < 16 && event(id + ".f" + (n + 1)) != null) n++;
        return BulletFxBase.family(id, n, rand(r));
    }

    // explosive: a round that blows up there; its own blast is loud enough, the hit sound stays at the rule's volume
    public static void blockHit(World level, BlockHit hit, Vec3 dir, boolean explosive) {
        HIT_STAFF.dir = dir;
        HIT_STEPS.blockHit(level, hit, dir.xCoord, dir.yCoord, dir.zCoord, explosive);
    }

    private static Block blockOf(Object state) {
        return BlockStates.block((Integer) state);
    }

    private static String id(Block b) {
        return BlockIds.canonical(Block.blockRegistry.getNameForObject(b));
    }

    private static final HitStaff HIT_STAFF = new HitStaff();
    private static final BulletHitSteps<World, BlockHit> HIT_STEPS = new BulletHitSteps<>(HIT_STAFF);

    private static final class HitStaff implements BulletHitSteps.Staff<World, BlockHit> {
        private static final BulletServer.Reads NAMES = new BulletServer.Reads();
        private Vec3 dir, at, p0;
        public boolean window(BlockHit hit) { return hit instanceof ModelSurface.GlassHit; }
        public Object glass() { return BlockStates.number(Blocks.glass, 0); }
        public Object state(World level, BlockHit hit) { return WorldLog.state(level, hit.pos); }
        public boolean enabled() { return Config.bulletFx; }
        public boolean air(Object state) { return blockOf(state).getMaterial() == Material.air; }
        // 1.7.10's machines are blocks of their own: the rules of the block are the machine's (Cells)
        public Object ruleState(World level, BlockHit hit, Object state) { return state; }
        public BulletRuleText.Effect effect(Object state) { return BulletRules.hit((Integer) state); }
        public void logRule(World level, BlockHit hit, Object state, Object rule, BulletRuleText.Effect fx, boolean explosive) {
            if (TestLog.client) TestLog.c(TestLog.shot(), "fx", "block", BlockStates.state((Integer) rule), "pos", hit.pos,
                    "material", WorldLog.material(level, hit), "sound", fx.sound() == null ? "none" : fx.sound().id(), "particles", fx.particles().size(),
                    "full", full(level, hit, state), "explosive", explosive, "fxOn", Config.bulletFx);
        }
        public Object location(BlockHit hit) { return hit.hitVec; }
        public double x(Object point) { return ((Vec3) point).xCoord; }
        public double y(Object point) { return ((Vec3) point).yCoord; }
        public double z(Object point) { return ((Vec3) point).zCoord; }
        public int face(BlockHit hit) { return hit.sideHit; }
        public int nearest(double x, double y, double z) { return BlockHit.nearest(x, y, z); }
        public int nx(int face) { return BlockHit.stepX(face); }
        public int ny(int face) { return BlockHit.stepY(face); }
        public int nz(int face) { return BlockHit.stepZ(face); }
        public boolean inside(World level, double x, double y, double z) { return insideCollision(level, Vecs.at(x, y, z)); }
        public Object random(World level) { return level.rand; }
        public GameRandom gameRandom(Object random) { return rand((Random) random); }
        public void place(BlockHit hit, boolean walked, double ax, double ay, double az, double x, double y, double z) {
            at = walked ? Vecs.at(ax, ay, az) : hit.hitVec;
            p0 = Vecs.at(x, y, z);
        }
        public boolean noTexture(Object state) { return noParticleTexture((Integer) state); }
        public boolean model(Object state) { return BlockQuads.model(blockOf(state)); }
        public Object block(Object state) { return blockOf(state); }
        public void noteHit(Object state, BulletRuleText.Effect fx) {
            GunFeel.LOGGER.info("Bullet hit effects on {}: render type {}, particle texture {}, {} particle kinds, sound {}",
                    id(blockOf(state)), blockOf(state).getRenderType(), noParticleTexture((Integer) state) ? "missing" : "ok",
                    fx.particles().size(), fx.sound() == null ? "none" : fx.sound().id());
        }
        public boolean full(World level, BlockHit hit, Object state) { return BlockStates.factsOf((Integer) state).fullCollision(); }
        public @Nullable Object crumbs(World level, BlockHit hit, Object hitAt, double dx, double dy, double dz) {
            return crumbsAt(level, hit.pos, (Vec3) hitAt, dir);
        }
        public @Nullable Object particle(String name, Object state, BlockHit hit) { return NAMES.particle(name, (Integer) state); }
        public Object iron() { return BlockStates.number(Blocks.iron_block, 0); }
        public void emit(World level, BlockHit hit, Object particle, double x, double y, double z, double vx, double vy, double vz) {
            BulletFx.emit(level, (String) particle, hit.pos, p0, vx, vy, vz);
        }
        @SuppressWarnings("unchecked")
        public void spawn(World level, Object drawn, double x, double y, double z, double vx, double vy, double vz) {
            BulletFx.spawn((CrumbPick.At<RenderedMesh.Tri>) drawn, level, p0, vx, vy, vz);
        }
        @SuppressWarnings("unchecked")
        public void logParticles(World level, BlockHit hit, Object state, int emitted, boolean full,
                double x, double y, double z, Object hitAt, @Nullable Object object) {
            if (!TestLog.client) return;
            CrumbPick.At<RenderedMesh.Tri> drawn = (CrumbPick.At<RenderedMesh.Tri>) object;
            // fx.particles in the log are the rule's kinds; here the particles given to the game
            IIcon icon = drawn != null ? null : blockOf(state).getIcon(1, BlockStates.meta((Integer) state));
            TestLog.c(TestLog.shot(), "fx_particles", "block", BlockStates.state((Integer) state), "pos", hit.pos,
                    "requested", emitted, "full", full, "at", p0, "hitAt", hitAt,
                    "texture", drawn != null ? RenderedMesh.texName(drawn.tri().tex()) : icon == null ? "none" : icon.getIconName());
        }
        public String family(String id, Object random) { return familyOf(id, (Random) random); }
        public @Nullable Object blockSound(Object state) { return event(blockOf(state).stepSound.getStepResourcePath()); }
        public @Nullable Object event(String id) { return BulletFx.event(id); }
        public void play(World level, double x, double y, double z, Object sound, float volume, float pitch, float range) {
            BulletFx.play(level, at, (String) sound, volume, pitch, range);
        }
    }

    // A particle by its name. A block's crumbs are the game's own, placed where the bullet met the hitbox, but with the
    // texture of the block that was hit, at its place: the game would take that of the block's own state alone
    private static void emit(World level, String name, BlockAt hit, Vec3 at, double vx, double vy, double vz) {
        int[] crack = crack(name);
        if (crack == null) {
            level.spawnParticle(name, at.xCoord, at.yCoord, at.zCoord, vx, vy, vz);
            return;
        }
        Block b = Block.getBlockById(crack[0]);
        if (b.getMaterial() == Material.air) return;
        int side = level.rand.nextInt(6);
        EntityDiggingFX fx = new EntityDiggingFX(level, at.xCoord, at.yCoord, at.zCoord, vx, vy, vz, b, crack[1], side);
        if (level.getBlock(hit.x(), hit.y(), hit.z()) == b) {
            IIcon icon = b.getIcon(level, hit.x(), hit.y(), hit.z(), side);
            if (icon != null) fx.setParticleIcon(icon);
            fx.applyColourMultiplier(hit.x(), hit.y(), hit.z());
        } else {
            fx.applyRenderColor(crack[1]);
        }
        Minecraft.getMinecraft().effectRenderer.addEffect(fx);
        Wiring.checks().particleAdded();
    }

    /** "blockcrack_12_3" as {12, 3}: the block's number and meta; null for another particle */
    static int @Nullable [] crack(String name) {
        if (!name.startsWith("blockcrack_")) return null;
        String[] p = name.split("_", 3);
        try {
            return new int[] {Integer.parseInt(p[1]), p.length > 2 ? Integer.parseInt(p[2]) : 0};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // a sound heard over `range` blocks, fading out to it, and over its own distance when that is more (SoundReach):
    // another player's bullet hitting the ground 12 blocks away was all but silent
    private static void play(World level, Vec3 at, String e, float volume, float pitch, float range) {
        // the copies play the same track: the same seed, the same pick
        long seed = level.rand.nextLong();
        Vec3 ear = ear();
        double[] p = PLACE;
        if (!SoundReach.placed(at.xCoord, at.yCoord, at.zCoord, ear.xCoord, ear.yCoord, ear.zCoord, Math.max(range, SoundReach.of(e)), p)) return;
        ResourceLocation id = new ResourceLocation(e);
        SoundEventAccessorComposite event = sounds().getSound(id);
        if (event == null) return;
        Random pick = ((SoundEventAccess) event).gunfeel$random();
        // each copy at most 1, so each fades over the same distance
        int copies = BulletFxBase.copies(volume);
        for (int i = 0; i < copies; i++) {
            pick.setSeed(seed);
            sounds().playSound(new PositionedSoundRecord(id, volume / copies, pitch, (float) p[0], (float) p[1], (float) p[2]));
        }
    }

    // a sound by itself, as 26.2's playLocalSound: heard over its own distance, farther when louder than 1
    private static void playLocal(Vec3 at, String e, float volume, float pitch) {
        Vec3 ear = ear();
        double[] p = PLACE;
        if (!SoundReach.placed(at.xCoord, at.yCoord, at.zCoord, ear.xCoord, ear.yCoord, ear.zCoord, SoundReach.of(e) * Math.max(1F, volume), p)) return;
        sounds().playSound(new PositionedSoundRecord(new ResourceLocation(e), Math.min(1F, volume), pitch, (float) p[0], (float) p[1], (float) p[2]));
    }

    // where 1.7.10 hears from (SoundManager.setListener): the viewer, not the camera behind them
    private static Vec3 ear() {
        EntityLivingBase v = Minecraft.getMinecraft().renderViewEntity;
        return v == null ? Vecs.zero() : Vecs.at(v.posX, v.posY, v.posZ);
    }

    private static boolean insideCollision(World level, Vec3 p) {
        BlockAt bp = BlockAt.of(p.xCoord, p.yCoord, p.zCoord);
        Block b = level.getBlock(bp.x(), bp.y(), bp.z());
        if (b.getMaterial() == Material.air) return false;
        for (AxisAlignedBB a : PassableClip.collision(level, bp, b)) if (a.expand(0.01, 0.01, 0.01).isVecInside(p)) return true;
        return false;
    }

    private static final Map<Integer, Boolean> NO_TEXTURE = new HashMap<>();

    /** the atlas was loaded anew (TextureStitchEvent.Post) */
    static void texturesLoaded() {
        NO_TEXTURE.clear();
    }

    private static boolean noTexture(@Nullable IIcon icon) {
        return icon == null || icon instanceof TextureAtlasSprite s && BlockSprites.missing(s);
    }

    // a crumb takes the texture of any of the block's sides: one that has none is enough
    private static boolean noParticleTexture(int state) {
        return NO_TEXTURE.computeIfAbsent(state, n -> {
            try {
                Block b = BlockStates.block(n);
                for (int side = 0; side < 6; side++) if (noTexture(b.getIcon(side, BlockStates.meta(n)))) return true;
                return false;
            } catch (RuntimeException e) {
                return true;
            }
        });
    }

    // the drawn model under a hit point (CrumbPick): the bullet's line through the hit (the hit is on the block's cells
    // or hitbox, up to a cell off the model)
    private static CrumbPick.@Nullable At<RenderedMesh.Tri> crumbsAt(World level, BlockAt pos, Vec3 at, Vec3 dir) {
        Vec3 nd0 = Vecs.normalize(dir);
        // the server's hit may be on the block's hitbox, the model deeper in: up to 3 blocks along the line
        Vec3 a = Vecs.minus(at, Vecs.scale(nd0, 0.5)), b = Vecs.add(at, Vecs.scale(nd0, 3));
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(Math.min(a.xCoord, b.xCoord), Math.min(a.yCoord, b.yCoord), Math.min(a.zCoord, b.zCoord),
                Math.max(a.xCoord, b.xCoord), Math.max(a.yCoord, b.yCoord), Math.max(a.zCoord, b.zCoord)).expand(0.5, 0.5, 0.5);
        List<RenderedMesh.Tri> near = new ArrayList<>(RenderedMesh.within(level, box));
        // a window's clear pixels have no colour to give
        near.removeIf(t -> t.tex() instanceof RenderedMesh.Window);
        int drawnBy = near.size();
        // block models only of the machine's own mod (its other blocks): the line runs on through the hitbox,
        // past the model, into the grass and stone behind it
        String ns = namespace(level, pos);
        AxisAlignedBB cell = AxisAlignedBB.getBoundingBox(pos.x(), pos.y(), pos.z(), pos.x() + 1, pos.y() + 1, pos.z() + 1);
        for (RenderedMesh.Tri t : RenderedMesh.models(level, box, pos, cell, new boolean[1], Collections.newSetFromMap(new IdentityHashMap<>())))
            if (t.block() == null || t.block().equals(pos) || namespace(level, t.block()).equals(ns)) near.add(t);
        CrumbPick.why = "no triangles";
        CrumbPick.At<RenderedMesh.Tri> got = CrumbPick.find(near, at.xCoord, at.yCoord, at.zCoord, dir.xCoord, dir.yCoord, dir.zCoord,
                t -> RenderedMesh.texName(t.tex()));
        note(level, pos, drawnBy, near.size() - drawnBy, got);
        return got;
    }

    private static String namespace(World level, BlockAt p) {
        String id = id(level.getBlock(p.x(), p.y(), p.z()));
        return id.substring(0, id.indexOf(':') + 1);
    }

    // the first few hits on each kind of block: what the crumbs were made from, to the log
    private static void note(World level, BlockAt pos, int drawnBy, int models, CrumbPick.@Nullable At<RenderedMesh.Tri> got) {
        Block block = level.getBlock(pos.x(), pos.y(), pos.z());
        if (!DustCrumbs.note(block)) return;
        String what = "none";
        if (got != null) {
            int c = got.tri().tex().color(got.u(), got.v());
            what = String.format(Locale.ROOT, "%s colour #%08x", RenderedMesh.texName(got.tri().tex()), c);
        }
        GunFeel.LOGGER.info("Bullet crumbs on {}: {} renderer triangles, {} model triangles near, {}; crumbs from {}",
                id(block), drawnBy, models, CrumbPick.why, what);
    }

    // one crumb: a pixel near the hit (up to 2 pixels off), shaded as block crumbs are
    private static void spawn(CrumbPick.At<RenderedMesh.Tri> c, World level, Vec3 p, double vx, double vy, double vz) {
        Minecraft.getMinecraft().effectRenderer.addEffect(make(c, level, p, vx, vy, vz));
    }

    private static EntityFX make(CrumbPick.At<RenderedMesh.Tri> at, World level, Vec3 p, double vx, double vy, double vz) {
        int c = BulletFxBase.crumbColor(at.tri().tex(), at.u(), at.v(), at.du(), at.dv(), rand(level.rand));
        EntityDiggingFX particle = new EntityDiggingFX(level, p.xCoord, p.yCoord, p.zCoord, vx, vy, vz, Blocks.snow, 0);
        particle.setRBGColorF(BulletFxBase.shade(c, 16), BulletFxBase.shade(c, 8), BulletFxBase.shade(c, 0));
        return particle;
    }

    private static final DustCrumbs<World> DUST = new DustCrumbs<>(new DustStaff());

    /**
     * Block crumbs anyone makes (NTM's explosion debris, the game's) of a block with no texture for them (purple and
     * black squares): crumbs of the machine's drawn colours there instead, else steel-grey ones; any other particle as
     * it is (MixinMachineCrumbs).
     */
    public static EntityFX crumb(EntityFX made) {
        if (!(made instanceof EntityDiggingFX) || !noTexture(((EntityFXAccess) made).gunfeel$icon()) || !Feature.BULLETS.on()) return made;
        EntityFX p = (EntityFX) DUST.missingTextureCrumb(made.worldObj, ((DiggingFXAccess) made).gunfeel$block(), made.posX, made.posY, made.posZ,
                made.motionX, made.motionY, made.motionZ);
        if (p == null) return made;
        // it was scattered, slowed and sized as it was made
        p.motionX = made.motionX;
        p.motionY = made.motionY;
        p.motionZ = made.motionZ;
        ((EntityFXAccess) p).gunfeel$scale(((EntityFXAccess) made).gunfeel$scale());
        return p;
    }

    // of a crumb only its block is known: a state here is the block
    private static final class DustStaff implements DustCrumbs.Staff<World> {
        public boolean air(Object state) { return ((Block) state).getMaterial() == Material.air; }
        // asked of the crumb itself (crumb)
        public boolean noTexture(Object state) { return true; }
        public Object point(double x, double y, double z) { return Vecs.at(x, y, z); }
        public Object state(World level, int x, int y, int z) { return level.getBlock(x, y, z); }
        public Object position(int x, int y, int z) { return new BlockAt(x, y, z); }
        public long tick(World level) { return level.getTotalWorldTime(); }
        public @Nullable Object crumbs(World level, Object pos, Object at, double dx, double dy, double dz) {
            return crumbsAt(level, (BlockAt) pos, (Vec3) at, Vecs.at(dx, dy, dz));
        }
        @SuppressWarnings("unchecked")
        public Object make(Object crumbs, World level, Object at, double vx, double vy, double vz) {
            return BulletFx.make((CrumbPick.At<RenderedMesh.Tri>) crumbs, level, (Vec3) at, vx, vy, vz);
        }
        public Object iron(World level, double x, double y, double z, double vx, double vy, double vz) {
            return new EntityDiggingFX(level, x, y, z, vx, vy, vz, Blocks.iron_block, 0);
        }
    }

    /** where the eyes are now: 1.7.10's posY is yOffset above the feet on the client (EntityBody) */
    static Vec3 eyes(EntityLivingBase e) {
        return Vecs.at(e.posX, e.posY - e.yOffset + e.ySize + EntityBody.of(e).eyeHeight(), e.posZ);
    }

    // a bullet passing the player: the nearest point of its stretch to the eyes, and how far
    public record Pass(Vec3 near, double d) {
    }

    // a stretch a bullet flew this frame, a..b, as it passes the player's eyes: the nearest point is along the stretch,
    // not its end (else it is still coming or already gone); null when it is not, or it is the player's own bullet.
    // The one pass both the whizz and the suppression go by (Tracers)
    public static @Nullable Pass pass(int owner, Vec3 a, Vec3 b) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || owner == mc.thePlayer.getEntityId()) return null;
        Vec3 eye = eyes(mc.thePlayer);
        double[] q = PASS;
        if (!BulletFxBase.pass(a.xCoord, a.yCoord, a.zCoord, b.xCoord, b.yCoord, b.zCoord, eye.xCoord, eye.yCoord, eye.zCoord, q)) return null;
        return new Pass(Vecs.at(q[0], q[1], q[2]), q[3]);
    }

    // the bullet whizzes when it passed within the rule's radius of the player's eyes; true when it did, so it whizzes once
    public static boolean whizz(World level, Pass p, double speed) {
        if (!Config.bulletFx) return false;
        BulletRuleText.Whizz w = BulletRules.whizz();
        if (w.sound() == null || w.radius() <= 0F) return false;
        double d = p.d();
        if (d > w.radius()) return false;
        String e = event(w.sound().id());
        if (e == null) return false;
        GameRandom r = rand(level.rand);
        // closer: louder and a little higher; faster bullets higher too
        float close = BulletFxBase.close(d, w.radius());
        float vol = BulletFxBase.whizzVolume(w.sound().volume(), close);
        float pitch = BulletFxBase.whizzPitch(w.sound().pitch(), speed, close, r);
        playLocal(p.near(), e, vol, pitch);
        // passing right by the head: the snap of the bullet's shock wave on top
        if (w.crack() != null && d <= w.crackRadius()) {
            String c = event(w.crack().id());
            if (c != null) {
                float cv = BulletFxBase.crackVolume(w.crack().volume(), d, w.crackRadius());
                playLocal(p.near(), c, cv, BulletFxBase.pitch(w.crack().pitch(), r));
            }
        }
        return true;
    }

    // the in-flight sound of one bullet, following it until it stops
    public static void fly(Supplier<Vec3> where, BooleanSupplier flying) {
        if (!Config.bulletFx) return;
        BulletRuleText.Sound s = BulletRules.fly();
        if (s == null) return;
        String e = event(s.id());
        if (e == null) return;
        sounds().playSound(new Flying(e, s, where, flying));
    }

    private static final class Flying extends MovingSound {
        private final Supplier<Vec3> where;
        private final BooleanSupplier flying;

        Flying(String e, BulletRuleText.Sound s, Supplier<Vec3> where, BooleanSupplier flying) {
            super(new ResourceLocation(e));
            this.where = where;
            this.flying = flying;
            this.repeat = true;
            this.field_147665_h = 0; // no wait between its rounds
            this.volume = s.volume();
            this.field_147663_c = s.pitch();
            move();
        }

        private void move() {
            Vec3 p = where.get();
            xPosF = (float) p.xCoord;
            yPosF = (float) p.yCoord;
            zPosF = (float) p.zCoord;
        }

        @Override
        public void update() {
            if (!flying.getAsBoolean()) {
                donePlaying = true;
                return;
            }
            move();
        }
    }
}
