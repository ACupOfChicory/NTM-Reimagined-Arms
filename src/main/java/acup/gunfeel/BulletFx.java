package acup.gunfeel;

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

    // the render thread's scratch: where a hit's bits fly (read by every bit), one bit's velocity, where a sound is
    // set, a pass's nearest point and distance; each its own, so none overwrites another before its last read
    private static final double[] OUT = new double[3], VEL = new double[3], PLACE = new double[3], PASS = new double[4];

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
        // a machine's window (MachineGlass): the sound and crumbs of glass
        boolean window = hit instanceof ModelSurface.GlassHit;
        BlockState state = window ? net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState() : level.getBlockState(hit.getBlockPos());
        if (!Config.bulletFx) return;
        if (state.isAir()) return;
        // a cell of an NTM multiblock (the shared multiblock_cell_* blocks): the rules of its machine
        BlockState ruleState = window ? state : Cells.ruleState(level, hit.getBlockPos(), state);
        BulletRuleText.Effect fx = BulletRules.hit(ruleState);
        if (TestLog.client) TestLog.c(TestLog.shot(), "fx", "block", ruleState, "pos", hit.getBlockPos(), "material", WorldLog.material(level, hit),
                "sound", fx.sound() == null ? "none" : fx.sound().id(), "particles", fx.particles().size(),
                "full", state.isCollisionShapeFullBlock(level, hit.getBlockPos()), "explosive", explosive, "fxOn", Config.bulletFx);
        if (fx.empty()) return;
        Vec3 at = hit.getLocation();
        Direction face = hit.getDirection();
        Vec3 hitAt = at;
        // a hit inside the block's collision box (a bar of a grate or scaffold, inside its full cube): the crumbs start
        // where the bullet came into the box, else they are stuck inside it
        // (or of the grate in front of it the bullet came through): back along its line until out of every one
        Vec3 back = dir.normalize().scale(-0.04);
        Vec3 probe = at.add(new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()).scale(0.02));
        boolean walked = false;
        for (int i = 0; i < 80 && !window && insideCollision(level, probe); i++) {
            probe = probe.add(back);
            walked = true;
        }
        if (walked) {
            at = probe;
            face = Direction.getApproximateNearest(-dir.x, -dir.y, -dir.z);
        }
        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        // the bullet's direction bounced off the face, so the bits fly back towards the shooter
        double[] out = OUT;
        BulletFxBase.out(dir.x, dir.y, dir.z, n.x, n.y, n.z, out);
        RandomSource r = level.getRandom();
        GameRandom gr = rand(r);
        Vec3 p0 = at.add(n.scale(0.02));
        CrumbPick.At<RenderedMesh.Tri> drawn = null;
        boolean looked = false;
        // a block drawn by its renderer (NTM's machines) has no texture for crumbs (the purple and black "missing"
        // squares) or an odd one (its item's icon): crumbs of the colours its model has where the bullet hit
        boolean byRenderer = noParticleTexture(state) || state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL;
        if (HIT_NOTED.merge(state.getBlock(), 1, Integer::sum) <= 5)
            GunFeel.LOGGER.info("Bullet hit effects on {}: render shape {}, particle texture {}, {} particle kinds, sound {}",
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()), state.getRenderShape(),
                    noParticleTexture(state) ? "missing" : "ok", fx.particles().size(), fx.sound() == null ? "none" : fx.sound().id());
        // only full blocks give off particles: on grates, scaffold, slabs and the like they got stuck inside the
        // model; the sound stays
        boolean full = window || state.isCollisionShapeFullBlock(level, hit.getBlockPos());
        int emitted = 0;
        for (BulletRuleText.Particle part : full ? fx.particles() : java.util.List.<BulletRuleText.Particle>of()) {
            int count = Config.scaledCount(part.count(), Config.particleScale, r.nextDouble());
            if (part.id().equalsIgnoreCase("block") && byRenderer) {
                if (!looked) {
                    looked = true;
                    drawn = crumbsAt(level, hit.getBlockPos(), hitAt, dir);
                }
                if (drawn == null) {
                    // no drawn model there: the block's own crumbs after all (no texture for them: steel-grey ones)
                    ParticleOptions o = BulletServer.particle("block", noParticleTexture(state)
                            ? net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState() : state);
                    if (o instanceof net.minecraft.core.particles.BlockParticleOption block)
                        o = new net.minecraft.core.particles.BlockParticleOption(block.getType(), block.getState(), hit.getBlockPos());
                    for (int i = 0; o != null && i < count; i++) {
                        BulletFxBase.scatter(out, gr, VEL);
                        emitted++;
                        emit(level, o, hit.getBlockPos(), p0, VEL[0], VEL[1], VEL[2]);
                    }
                }
                if (drawn != null) {
                    for (int i = 0; i < count; i++) {
                        BulletFxBase.scatter(out, gr, VEL);
                        emitted++;
                        spawn(drawn, level, p0, VEL[0], VEL[1], VEL[2]);
                    }
                }
                continue;
            }
            ParticleOptions o = BulletServer.particle(part.id(), state);
            if (o == null) continue;
            if (o instanceof net.minecraft.core.particles.BlockParticleOption block) o = new net.minecraft.core.particles.BlockParticleOption(block.getType(), block.getState(), hit.getBlockPos());
            for (int i = 0; i < count; i++) {
                emitted++;
                BulletFxBase.scatter(out, gr, VEL);
                emit(level, o, hit.getBlockPos(), p0, VEL[0], VEL[1], VEL[2]);
            }
        }
        // В логе fx.particles — виды из правила, а не число созданных частиц. Здесь — число частиц, переданных движку.
        if (TestLog.client) TestLog.c(TestLog.shot(), "fx_particles", "block", state, "pos", hit.getBlockPos(),
                "requested", emitted, "full", full, "at", p0, "hitAt", hitAt,
                "texture", drawn != null ? RenderedMesh.texName(drawn.tri().tex())
                        : net.minecraft.client.Minecraft.getInstance().getModelManager().getBlockStateModelSet()
                                .getParticleMaterial(state, level, hit.getBlockPos()).sprite().contents().name());
        BulletRuleText.Sound s = fx.sound();
        if (s == null) return;
        String id = s.id().equalsIgnoreCase("block") ? "block" : familyOf(s.id(), r);
        SoundEvent e = id.equals("block") ? state.getSoundType().getHitSound() : event(id);
        if (e == null) return;
        float volume = BulletFxBase.hitVolume(s.volume(), explosive);
        if (volume <= 0F) return;
        play(level, at, e, volume, BulletFxBase.pitch(s.pitch(), gr), fx.range());
    }

    // Обычная физика TerrainParticle; место появления остаётся на входе в хитбокс.
    // Спрайт берём явно из блока попадания, а не из блока в месте появления частицы.
    private static void emit(ClientLevel level, ParticleOptions option, net.minecraft.core.BlockPos hit, Vec3 at,
            double vx, double vy, double vz) {
        if (option instanceof net.minecraft.core.particles.BlockParticleOption block) {
            BlockState state = block.getState();
            if (!state.isAir() && state.shouldSpawnTerrainParticles()) {
                Minecraft.getInstance().particleEngine.add(new HitCrumb(level, at, vx, vy, vz, state, hit));
                ClientSmoke.particleAdded();
            }
        } else {
            level.addParticle(option, at.x, at.y, at.z, vx, vy, vz);
        }
    }

    private static final class HitCrumb extends net.minecraft.client.particle.TerrainParticle {
        HitCrumb(ClientLevel level, Vec3 at, double vx, double vy, double vz, BlockState state, net.minecraft.core.BlockPos hit) {
            super(level, at.x, at.y, at.z, vx, vy, vz, state, hit);
            setSprite(Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(state, level, hit).sprite());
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
        Vec3 ear = Minecraft.getInstance().gameRenderer.mainCamera().position();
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

    private static final java.util.Map<net.minecraft.world.level.block.Block, Integer> HIT_NOTED = new java.util.HashMap<>();
    private static final java.util.Map<BlockState, Boolean> NO_TEXTURE = new java.util.IdentityHashMap<>();

    private static boolean noParticleTexture(BlockState state) {
        return NO_TEXTURE.computeIfAbsent(state, st -> {
            try {
                var sprite = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(st).sprite();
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

    private static final java.util.Map<net.minecraft.world.level.block.Block, Integer> NOTED = new java.util.HashMap<>();

    // the first few hits on each kind of block: what the crumbs were made from, to the log
    private static void note(ClientLevel level, net.minecraft.core.BlockPos pos, int drawnBy, int models, CrumbPick.@Nullable At<RenderedMesh.Tri> got) {
        var block = level.getBlockState(pos).getBlock();
        int n = NOTED.merge(block, 1, Integer::sum);
        if (n > 5) return;
        String what = "none";
        if (got != null) {
            int c = got.tri().tex().color(got.u(), got.v());
            what = String.format(java.util.Locale.ROOT, "%s colour #%08x", RenderedMesh.texName(got.tri().tex()), c);
        }
        GunFeel.LOGGER.info("Bullet crumbs on {}: {} renderer triangles, {} model triangles near, {}; crumbs from {}",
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

    // where a block's crumbs were looked up this tick: an explosion makes a dozen at once
    private static net.minecraft.core.BlockPos dustPos;
    private static long dustTick = Long.MIN_VALUE;
    private static CrumbPick.@Nullable At<RenderedMesh.Tri> dustCrumbs;

    // block crumbs anyone makes (NTM's explosion debris, vanilla's) of a block with no particle texture (NTM's
    // machine cells: purple and black squares): crumbs of the machine's drawn colours there instead, else steel-grey
    // ones; null for every other block, made as usual
    public static net.minecraft.client.particle.@Nullable Particle missingTextureCrumb(ClientLevel level, BlockState state,
            double x, double y, double z, double vx, double vy, double vz) {
        if (state.isAir() || !noParticleTexture(state)) return null;
        Vec3 at = new Vec3(x, y, z);
        net.minecraft.core.BlockPos c = net.minecraft.core.BlockPos.containing(x, y, z), pos = null;
        double best = Double.MAX_VALUE;
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) {
            if (level.getBlockState(q) != state) continue;
            double d = Vec3.atCenterOf(q).distanceToSqr(at);
            if (d < best) {
                best = d;
                pos = q.immutable();
            }
        }
        CrumbPick.At<RenderedMesh.Tri> crumbs = null;
        if (pos != null) {
            long tick = level.getGameTime();
            if (tick == dustTick && pos.equals(dustPos)) {
                crumbs = dustCrumbs;
            } else {
                Vec3 dir = Vec3.atCenterOf(pos).subtract(at);
                if (dir.lengthSqr() < 0.01) dir = new Vec3(0, -1, 0);
                crumbs = crumbsAt(level, pos, at, dir);
                dustTick = tick;
                dustPos = pos;
                dustCrumbs = crumbs;
            }
        }
        if (crumbs != null) return make(crumbs, level, at, vx, vy, vz);
        return new net.minecraft.client.particle.TerrainParticle(level, x, y, z, vx, vy, vz,
                net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState());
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
