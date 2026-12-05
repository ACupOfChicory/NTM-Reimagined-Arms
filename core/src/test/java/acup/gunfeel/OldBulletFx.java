package acup.gunfeel;

import static acup.gunfeel.BallisticsContract.*;
import acup.gunfeel.BallisticsContract.CrumbPick;
import acup.gunfeel.BallisticsContract.BulletServer;
import acup.gunfeel.BallisticsContract.BulletRules;
import acup.gunfeel.BallisticsContract.TestLog;
import acup.gunfeel.BallisticsContract.GunFeel;
import acup.gunfeel.BallisticsContract.WorldLog;
import acup.gunfeel.BallisticsContract.Cells;
import acup.gunfeel.BallisticsContract.RenderedMesh;
import acup.gunfeel.BallisticsContract.ModelSurface;

/** Decision bodies copied from git show ba5743f:src/main/java/acup/gunfeel/BulletFx.java; only game types are substituted. */
final class OldBulletFx {
    private static final java.util.Map<Object, Integer> NOTED = new java.util.HashMap<>();

    private static CrumbPick.At<RenderedMesh.Tri> crumbsAt(ClientLevel l, BlockPos p, Vec3 at, Vec3 dir) {
        CrumbPick.At<RenderedMesh.Tri> got = pick(l, p, at, dir);
        note(l, p, 2, 3, got);
        return got;
    }

    private static void note(ClientLevel level, BlockPos pos, int drawnBy, int models, CrumbPick.At<RenderedMesh.Tri> got) {
        var block = level.getBlockState(pos).getBlock();
        int n = NOTED.merge(block, 1, Integer::sum);
        if (n > 5) return;
        String what = "none";
        if (got != null) {
            int c = got.tri().tex().color(got.u(), got.v());
            what = String.format(java.util.Locale.ROOT, "%s colour #%08x", RenderedMesh.texName(got.tri().tex()), c);
        }
        GunFeel.LOGGER.info("Bullet crumbs on {}: {} renderer triangles, {} model triangles near, {}; crumbs from {}",
                BuiltInRegistries.BLOCK.getKey(block), drawnBy, models, CrumbPick.why, what);
    }
    public static void blockHit(ClientLevel level, BlockHitResult hit, Vec3 dir, boolean explosive) {
        // a machine's window (MachineGlass): the sound and crumbs of glass
        boolean window = hit instanceof ModelSurface.GlassHit;
        BlockState state = window ? Blocks.GLASS.defaultBlockState() : level.getBlockState(hit.getBlockPos());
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
        boolean byRenderer = noParticleTexture(state) || state.getRenderShape() != RenderShape.MODEL;
        if (HIT_NOTED.merge(state.getBlock(), 1, Integer::sum) <= 5)
            GunFeel.LOGGER.info("Bullet hit effects on {}: render shape {}, particle texture {}, {} particle kinds, sound {}",
                    BuiltInRegistries.BLOCK.getKey(state.getBlock()), state.getRenderShape(),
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
                            ? Blocks.IRON_BLOCK.defaultBlockState() : state);
                    if (o instanceof BlockParticleOption block)
                        o = new BlockParticleOption(block.getType(), block.getState(), hit.getBlockPos());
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
            if (o instanceof BlockParticleOption block) o = new BlockParticleOption(block.getType(), block.getState(), hit.getBlockPos());
            for (int i = 0; i < count; i++) {
                emitted++;
                BulletFxBase.scatter(out, gr, VEL);
                emit(level, o, hit.getBlockPos(), p0, VEL[0], VEL[1], VEL[2]);
            }
        }
        // fx.particles counts rule kinds; emitted counts particles handed to the engine.
        if (TestLog.client) TestLog.c(TestLog.shot(), "fx_particles", "block", state, "pos", hit.getBlockPos(),
                "requested", emitted, "full", full, "at", p0, "hitAt", hitAt,
                "texture", drawn != null ? RenderedMesh.texName(drawn.tri().tex())
                        : Minecraft.getInstance().getModelManager().getBlockStateModelSet()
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

    private static final double[] OUT = new double[3], VEL = new double[3];
    private static final java.util.Map<Object, Integer> HIT_NOTED = new java.util.HashMap<>();
    private static BlockPos dustPos;
    private static long dustTick = Long.MIN_VALUE;
    private static CrumbPick.At<RenderedMesh.Tri> dustCrumbs;

    public static Particle missingTextureCrumb(ClientLevel level, BlockState state,
            double x, double y, double z, double vx, double vy, double vz) {
        if (state.isAir() || !noParticleTexture(state)) return null;
        Vec3 at = new Vec3(x, y, z);
        BlockPos c = BlockPos.containing(x, y, z), pos = null;
        double best = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) {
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
        return new TerrainParticle(level, x, y, z, vx, vy, vz,
                Blocks.IRON_BLOCK.defaultBlockState());
    }
}
