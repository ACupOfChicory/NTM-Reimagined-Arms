package acup.ntmarms;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// Client side of BulletRules, from the bullets Tracers flies: what a block hit gives off, a bullet whizzing past the
// player, and the sound a bullet makes in flight.
public final class BulletFx {
    private BulletFx() {
    }

    private static @Nullable SoundEvent event(String id) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) return null;
        return BuiltInRegistries.SOUND_EVENT.getOptional(key).orElseGet(() -> SoundEvent.createVariableRangeEvent(key));
    }

    // the level's generator as core's: one wrapper while the generator is the same (no new one a hit, a bit or a whizz)
    private static @Nullable RandomSource lastSource;
    private static @Nullable GameRandom lastRandom;

    private static GameRandom rand(RandomSource r) {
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
    private static String familyOf(String id, RandomSource r) {
        Identifier key = Identifier.tryParse(id);
        if (key == null) return id;
        var sm = Minecraft.getInstance().getSoundManager();
        int n = 0;
        while (n < 16 && sm.getSoundEvent(key.withSuffix(".f" + (n + 1))) != null) n++;
        return BulletFxBase.family(id, n, rand(r));
    }

    // explosive: a round that blows up there; its own blast is loud enough, the hit sound stays at the rule's volume
    public static void blockHit(ClientLevel level, BlockHitResult hit, Vec3 dir, boolean explosive) {
        HIT_STAFF.dir = dir;
        HIT_STEPS.blockHit(level, hit, dir.x, dir.y, dir.z, explosive);
    }

    private static final HitStaff HIT_STAFF = new HitStaff();
    private static final BulletHitSteps<ClientLevel, BlockHitResult> HIT_STEPS = new BulletHitSteps<>(HIT_STAFF);

    private static final class HitStaff implements BulletHitSteps.Staff<ClientLevel, BlockHitResult> {
        private Vec3 dir, at, p0;
        public boolean window(BlockHitResult hit) { return hit instanceof ModelSurface.GlassHit; }
        public Object glass() { return net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(); }
        public Object state(ClientLevel level, BlockHitResult hit) {
            // a copycat: the crumbs and the sound of what it is clad in
            return Cladding.of(level, hit.getBlockPos(), level.getBlockState(hit.getBlockPos()), hit.getLocation(), hit.getDirection());
        }
        public boolean enabled() { return Config.bulletFx; }
        public boolean air(Object state) { return ((BlockState) state).isAir(); }
        public Object ruleState(ClientLevel level, BlockHitResult hit, Object state) {
            return Cells.machineState(level, hit.getBlockPos(), (BlockState) state);
        }
        public BulletRuleText.Effect effect(Object state) { return BulletRules.hit((BlockState) state); }
        public void logRule(ClientLevel level, BlockHitResult hit, Object state, Object rule, BulletRuleText.Effect fx, boolean explosive) {
            if (TestLog.client) TestLog.c(TestLog.shot(), "fx", "block", rule, "pos", hit.getBlockPos(), "material", WorldLog.material(level, hit),
                    "sound", fx.sound() == null ? "none" : fx.sound().id(), "particles", fx.particles().size(),
                    "full", ((BlockState) state).isCollisionShapeFullBlock(level, hit.getBlockPos()), "explosive", explosive, "fxOn", Config.bulletFx);
        }
        public Object location(BlockHitResult hit) { return hit.getLocation(); }
        public double x(Object point) { return ((Vec3) point).x; }
        public double y(Object point) { return ((Vec3) point).y; }
        public double z(Object point) { return ((Vec3) point).z; }
        public int face(BlockHitResult hit) { return hit.getDirection().get3DDataValue(); }
        //? if >=26 {
        public int nearest(double x, double y, double z) { return Direction.getApproximateNearest(x, y, z).get3DDataValue(); }
        //?} else {
        /*public int nearest(double x, double y, double z) { return Direction.getNearest(x, y, z).get3DDataValue(); }
        *///?}
        public int nx(int face) { return Direction.from3DDataValue(face).getStepX(); }
        public int ny(int face) { return Direction.from3DDataValue(face).getStepY(); }
        public int nz(int face) { return Direction.from3DDataValue(face).getStepZ(); }
        public boolean inside(ClientLevel level, double x, double y, double z) { return insideCollision(level, new Vec3(x, y, z)); }
        public Object random(ClientLevel level) { return level.getRandom(); }
        public GameRandom gameRandom(Object random) { return rand((RandomSource) random); }
        public void place(BlockHitResult hit, boolean walked, double ax, double ay, double az, double x, double y, double z) {
            at = walked ? new Vec3(ax, ay, az) : hit.getLocation();
            p0 = new Vec3(x, y, z);
        }
        public boolean noTexture(Object state) { return noParticleTexture((BlockState) state); }
        public boolean model(Object state) { return ((BlockState) state).getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL; }
        public Object block(Object state) { return ((BlockState) state).getBlock(); }
        public void noteHit(Object object, BulletRuleText.Effect fx) {
            BlockState state = (BlockState) object;
            NtmArms.LOGGER.info("Bullet hit effects on {}: render shape {}, particle texture {}, {} particle kinds, sound {}",
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()), state.getRenderShape(),
                    noParticleTexture(state) ? "missing" : "ok", fx.particles().size(), fx.sound() == null ? "none" : fx.sound().id());
        }
        public boolean full(ClientLevel level, BlockHitResult hit, Object state) {
            return ((BlockState) state).isCollisionShapeFullBlock(level, hit.getBlockPos());
        }
        public Object crumbs(ClientLevel level, BlockHitResult hit, Object hitAt, double dx, double dy, double dz) {
            return crumbsAt(level, hit.getBlockPos(), (Vec3) hitAt, dir);
        }
        public Object particle(String name, Object state, BlockHitResult hit) {
            ParticleOptions o = BulletServer.particle(name, (BlockState) state);
            //? if >=26 {
            if (o instanceof net.minecraft.core.particles.BlockParticleOption block)
                o = new net.minecraft.core.particles.BlockParticleOption(block.getType(), block.getState(), hit.getBlockPos());
            //?}
            return o;
        }
        public Object iron() { return net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState(); }
        public void emit(ClientLevel level, BlockHitResult hit, Object particle, double x, double y, double z, double vx, double vy, double vz) {
            BulletFx.emit(level, (ParticleOptions) particle, hit.getBlockPos(), p0, vx, vy, vz);
        }
        @SuppressWarnings("unchecked")
        public void spawn(ClientLevel level, Object drawn, double x, double y, double z, double vx, double vy, double vz) {
            BulletFx.spawn((CrumbPick.At<RenderedMesh.Tri>) drawn, level, p0, vx, vy, vz);
        }
        @SuppressWarnings("unchecked")
        public void logParticles(ClientLevel level, BlockHitResult hit, Object state, int emitted, boolean full,
                double x, double y, double z, Object hitAt, Object object) {
            CrumbPick.At<RenderedMesh.Tri> drawn = (CrumbPick.At<RenderedMesh.Tri>) object;
            // В логе fx.particles — виды из правила, а не число созданных частиц. Здесь — число частиц, переданных движку.
            if (TestLog.client) TestLog.c(TestLog.shot(), "fx_particles", "block", state, "pos", hit.getBlockPos(),
                    "requested", emitted, "full", full, "at", p0, "hitAt", hitAt,
                    "texture", drawn != null ? RenderedMesh.texName(drawn.tri().tex())
                            : particleSprite((BlockState) state, level, hit.getBlockPos()).contents().name());
        }
        public String family(String id, Object random) { return familyOf(id, (RandomSource) random); }
        public Object blockSound(Object state) { return ((BlockState) state).getSoundType().getHitSound(); }
        public Object event(String id) { return BulletFx.event(id); }
        public void play(ClientLevel level, double x, double y, double z, Object sound, float volume, float pitch, float range) {
            BulletFx.play(level, at, (SoundEvent) sound, volume, pitch, range);
        }
    }

    // Обычная физика TerrainParticle; место появления остаётся на входе в хитбокс.
    // Спрайт берём явно из блока попадания, а не из блока в месте появления частицы.
    private static void emit(ClientLevel level, ParticleOptions option, net.minecraft.core.BlockPos hit, Vec3 at,
            double vx, double vy, double vz) {
        if (option instanceof net.minecraft.core.particles.BlockParticleOption block) {
            BlockState state = block.getState();
            if (!state.isAir() && state.shouldSpawnTerrainParticles()) {
                Minecraft.getInstance().particleEngine.add(new HitCrumb(level, at, vx, vy, vz, state, hit));
                Wiring.checks().particleAdded();
            }
        } else {
            level.addParticle(option, at.x, at.y, at.z, vx, vy, vz);
        }
    }

    private static final class HitCrumb extends net.minecraft.client.particle.TerrainParticle {
        HitCrumb(ClientLevel level, Vec3 at, double vx, double vy, double vz, BlockState state, net.minecraft.core.BlockPos hit) {
            super(level, at.x, at.y, at.z, vx, vy, vz, state, hit);
            setSprite(particleSprite(state, level, hit));
        }
    }

    // a sound heard over `range` blocks, fading out to it. Minecraft fades a sound out within its attenuation
    // distance (sounds.json, 16 by default; another player's bullet hitting the ground 12 blocks away was all but
    // silent): set nearer the listener on the same line, so it comes from the same side but fades as if over `range`
    private static void play(ClientLevel level, Vec3 at, SoundEvent e, float volume, float pitch, float range) {
        long seed = level.getRandom().nextLong();
        var sm = Minecraft.getInstance().getSoundManager();
        // the track the copies below will play (same seed, same pick) and the distance it fades out over
        var probe = new net.minecraft.client.resources.sounds.SimpleSoundInstance(e, SoundSource.PLAYERS, 1F, 1F, RandomSource.create(seed), at.x, at.y, at.z);
        probe.resolve(sm);
        float fade = probe.getSound() == null ? 16F : Math.max(1, probe.getSound().getAttenuationDistance());
        //? if >=26 {
        Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
        //?} else {
        /*Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        *///?}
        double[] p = PLACE;
        if (!BulletFxBase.placed(at.x, at.y, at.z, ear.x, ear.y, ear.z, range, fade, p)) return;
        // each copy at most 1, so each fades over `fade`
        int copies = BulletFxBase.copies(volume);
        for (int i = 0; i < copies; i++) {
            sm.play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(e, SoundSource.PLAYERS, volume / copies, pitch,
                    RandomSource.create(seed), p[0], p[1], p[2]));
        }
    }

    private static boolean insideCollision(ClientLevel level, Vec3 p) {
        net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(p);
        BlockState st = level.getBlockState(bp);
        if (st.isAir()) return false;
        for (var b : st.getCollisionShape(level, bp).toAabbs()) if (b.move(bp).inflate(0.01).contains(p)) return true;
        return false;
    }

    // a block's particle sprite (at its place when known)
    private static net.minecraft.client.renderer.texture.TextureAtlasSprite particleSprite(BlockState state, @Nullable ClientLevel level,
            net.minecraft.core.@Nullable BlockPos pos) {
        //? if >=26 {
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        return (level == null ? models.getParticleMaterial(state) : models.getParticleMaterial(state, level, pos)).sprite();
        //?} else {
        /*var models = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper();
        return level == null ? models.getParticleIcon(state) : models.getTexture(state, level, pos);
        *///?}
    }

    private static final java.util.Map<BlockState, Boolean> NO_TEXTURE = new java.util.IdentityHashMap<>();

    private static boolean noParticleTexture(BlockState state) {
        return NO_TEXTURE.computeIfAbsent(state, st -> {
            try {
                var sprite = particleSprite(st, null, null);
                return sprite == null || sprite.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
            } catch (Exception e) {
                return true;
            }
        });
    }

    // the drawn model under a hit point (CrumbPick): the bullet's line through the hit (the hit is on the block's cells
    // or hitbox, up to a cell off the model)
    private static CrumbPick.@Nullable At<RenderedMesh.Tri> crumbsAt(ClientLevel level, net.minecraft.core.BlockPos pos, Vec3 at, Vec3 dir) {
        Vec3 nd0 = dir.normalize();
        // the server's hit may be on the block's hitbox, the model deeper in: up to 3 blocks along the line
        var box = new net.minecraft.world.phys.AABB(at.subtract(nd0.scale(0.5)), at.add(nd0.scale(3))).inflate(0.5);
        List<RenderedMesh.Tri> near = new java.util.ArrayList<>(RenderedMesh.within(level, box));
        // a window's clear pixels have no colour to give
        near.removeIf(t -> t.tex() instanceof RenderedMesh.Window);
        int drawnBy = near.size();
        // block models only of the machine's own mod (its other blocks): the line runs on through the hitbox,
        // past the model, into the grass and stone behind it
        String ns = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getNamespace();
        for (RenderedMesh.Tri t : RenderedMesh.models(level, box, pos, new net.minecraft.world.phys.AABB(pos), new boolean[1],
                java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()))) {
            if (t.block() == null || t.block().equals(pos)
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(t.block()).getBlock()).getNamespace().equals(ns))
                near.add(t);
        }
        CrumbPick.why = "no triangles";
        CrumbPick.At<RenderedMesh.Tri> got = CrumbPick.find(near, at.x, at.y, at.z, dir.x, dir.y, dir.z, t -> RenderedMesh.texName(t.tex()));
        note(level, pos, drawnBy, near.size() - drawnBy, got);
        return got;
    }

    // the first few hits on each kind of block: what the crumbs were made from, to the log
    private static void note(ClientLevel level, net.minecraft.core.BlockPos pos, int drawnBy, int models, CrumbPick.@Nullable At<RenderedMesh.Tri> got) {
        var block = level.getBlockState(pos).getBlock();
        if (!DustCrumbs.note(block)) return;
        String what = "none";
        if (got != null) {
            int c = got.tri().tex().color(got.u(), got.v());
            what = String.format(java.util.Locale.ROOT, "%s colour #%08x", RenderedMesh.texName(got.tri().tex()), c);
        }
        NtmArms.LOGGER.info("Bullet crumbs on {}: {} renderer triangles, {} model triangles near, {}; crumbs from {}",
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block), drawnBy, models, CrumbPick.why, what);
    }

    // one crumb: a pixel near the hit (up to 2 pixels off), shaded as block crumbs are
    private static void spawn(CrumbPick.At<RenderedMesh.Tri> c, ClientLevel level, Vec3 p, double vx, double vy, double vz) {
        Minecraft.getInstance().particleEngine.add(make(c, level, p, vx, vy, vz));
    }

    private static net.minecraft.client.particle.TerrainParticle make(CrumbPick.At<RenderedMesh.Tri> at, ClientLevel level, Vec3 p, double vx, double vy, double vz) {
        int c = BulletFxBase.crumbColor(at.tri().tex(), at.u(), at.v(), at.du(), at.dv(), rand(level.getRandom()));
        var particle = new net.minecraft.client.particle.TerrainParticle(level, p.x, p.y, p.z, vx, vy, vz,
                net.minecraft.world.level.block.Blocks.SNOW_BLOCK.defaultBlockState());
        particle.setColor(BulletFxBase.shade(c, 16), BulletFxBase.shade(c, 8), BulletFxBase.shade(c, 0));
        return particle;
    }

    private static final DustCrumbs<ClientLevel> DUST = new DustCrumbs<>(new DustStaff());

    // block crumbs anyone makes (NTM's explosion debris, vanilla's) of a block with no particle texture (NTM's
    // machine cells: purple and black squares): crumbs of the machine's drawn colours there instead, else steel-grey
    // ones; null for every other block, made as usual
    public static net.minecraft.client.particle.@Nullable Particle missingTextureCrumb(ClientLevel level, BlockState state,
            double x, double y, double z, double vx, double vy, double vz) {
        return (net.minecraft.client.particle.Particle) DUST.missingTextureCrumb(level, state, x, y, z, vx, vy, vz);
    }

    private static final class DustStaff implements DustCrumbs.Staff<ClientLevel> {
        private final net.minecraft.core.BlockPos.MutableBlockPos probe = new net.minecraft.core.BlockPos.MutableBlockPos();
        public boolean air(Object state) { return ((BlockState) state).isAir(); }
        public boolean noTexture(Object state) { return noParticleTexture((BlockState) state); }
        public Object point(double x, double y, double z) { return new Vec3(x, y, z); }
        public Object state(ClientLevel level, int x, int y, int z) { return level.getBlockState(probe.set(x, y, z)); }
        public Object position(int x, int y, int z) { return new net.minecraft.core.BlockPos(x, y, z); }
        public long tick(ClientLevel level) { return level.getGameTime(); }
        public Object crumbs(ClientLevel level, Object pos, Object at, double dx, double dy, double dz) {
            return crumbsAt(level, (net.minecraft.core.BlockPos) pos, (Vec3) at, new Vec3(dx, dy, dz));
        }
        @SuppressWarnings("unchecked")
        public Object make(Object crumbs, ClientLevel level, Object at, double vx, double vy, double vz) {
            return BulletFx.make((CrumbPick.At<RenderedMesh.Tri>) crumbs, level, (Vec3) at, vx, vy, vz);
        }
        public Object iron(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new net.minecraft.client.particle.TerrainParticle(level, x, y, z, vx, vy, vz,
                    net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState());
        }
    }

    // a bullet passing the player: the nearest point of its stretch to the eyes, and how far
    public record Pass(Vec3 near, double d) {
    }

    // a stretch a bullet flew this frame, a..b, as it passes the player's eyes: the nearest point is along the stretch,
    // not its end (else it is still coming or already gone); null when it is not, or it is the player's own bullet.
    // The one pass both the whizz and the suppression go by (Tracers)
    public static @Nullable Pass pass(int owner, Vec3 a, Vec3 b) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || owner == mc.player.getId()) return null;
        Vec3 eye = mc.player.getEyePosition();
        double[] q = PASS;
        if (!BulletFxBase.pass(a.x, a.y, a.z, b.x, b.y, b.z, eye.x, eye.y, eye.z, q)) return null;
        return new Pass(new Vec3(q[0], q[1], q[2]), q[3]);
    }

    // the bullet whizzes when it passed within the rule's radius of the player's eyes; true when it did, so it whizzes once
    public static boolean whizz(ClientLevel level, Pass p, double speed) {
        if (!Config.bulletFx) return false;
        BulletRuleText.Whizz w = BulletRules.whizz();
        if (w.sound() == null || w.radius() <= 0F) return false;
        Vec3 near = p.near();
        double d = p.d();
        if (d > w.radius()) return false;
        SoundEvent e = event(w.sound().id());
        if (e == null) return false;
        GameRandom r = rand(level.getRandom());
        // closer: louder and a little higher; faster bullets higher too
        float close = BulletFxBase.close(d, w.radius());
        float vol = BulletFxBase.whizzVolume(w.sound().volume(), close);
        float pitch = BulletFxBase.whizzPitch(w.sound().pitch(), speed, close, r);
        level.playLocalSound(near.x, near.y, near.z, e, SoundSource.PLAYERS, vol, pitch, false);
        // passing right by the head: the snap of the bullet's shock wave on top
        if (w.crack() != null && d <= w.crackRadius()) {
            SoundEvent c = event(w.crack().id());
            if (c != null) {
                float cv = BulletFxBase.crackVolume(w.crack().volume(), d, w.crackRadius());
                level.playLocalSound(near.x, near.y, near.z, c, SoundSource.PLAYERS, cv, BulletFxBase.pitch(w.crack().pitch(), r), false);
            }
        }
        return true;
    }

    // the in-flight sound of one bullet, following it until it stops
    public static void fly(Supplier<Vec3> where, BooleanSupplier flying) {
        if (!Config.bulletFx) return;
        BulletRuleText.Sound s = BulletRules.fly();
        if (s == null) return;
        SoundEvent e = event(s.id());
        if (e == null) return;
        Minecraft.getInstance().getSoundManager().play(new Flying(e, s, where, flying));
    }

    private static final class Flying extends AbstractTickableSoundInstance {
        private final Supplier<Vec3> where;
        private final BooleanSupplier flying;

        Flying(SoundEvent e, BulletRuleText.Sound s, Supplier<Vec3> where, BooleanSupplier flying) {
            super(e, SoundSource.PLAYERS, RandomSource.create());
            this.where = where;
            this.flying = flying;
            this.looping = true;
            this.delay = 0;
            this.volume = s.volume();
            this.pitch = s.pitch();
            move();
        }

        private void move() {
            Vec3 p = where.get();
            x = p.x;
            y = p.y;
            z = p.z;
        }

        @Override
        public void tick() {
            if (!flying.getAsBoolean()) {
                stop();
                return;
            }
            move();
        }
    }
}
