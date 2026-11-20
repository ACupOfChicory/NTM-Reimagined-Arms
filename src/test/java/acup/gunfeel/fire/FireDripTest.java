package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import acup.gunfeel.ParticleStandHooks;
import com.hbm.entity.effect.EntityFireLingering;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Реальные испускатели кубиков без окна и мира. */
class FireDripTest {
    @Test
    void everyDropHasItsOwnFlame() {
        VoxelFire.SIM.clear();
        try {
            VoxelFire.Lump flight = new VoxelFire.Lump(), wall = new VoxelFire.Lump(), ground = new VoxelFire.Lump();
            wall.face = 2;
            wall.sliding = true;
            flight.vx = 2;
            flight.vy = -1;
            ground.face = 1;
            int air = 0, sliding = 0, lying = 0;
            for (int i = 0; i < 60; i++) {
                air += VoxelFire.lumpFlames(flight, 1F / 60, 1);
                sliding += VoxelFire.lumpFlames(wall, 1F / 60, 1);
                lying += VoxelFire.lumpFlames(ground, 1F / 60, 1);
            }
            System.out.printf("Кубиков/с: полёт=%d, стена=%d, пол=%d%n", air, sliding, lying);
            assertTrue(air > 0 && sliding > 0, "У капли в полёте и на стене должен быть собственный огонь");
            assertEquals(20, air);
            assertEquals(20, sliding);
            assertEquals(40, lying);
        } finally {
            VoxelFire.SIM.clear();
        }
    }

    @Test
    void oldClientWallDropIsOnlyFuelEvenAfterLanding() {
        // В точности тип кубика, который выпускали Spot и VoxelFire.walls.
        FireCubes q = new FireCubes(100);
        q.spawn(0.5, 1.8, -0.06, 0, 0, -0.2F, 3, 0, FireCubes.FIRE, 0, FireStream.FALL, 0, -0.2F);
        int fire = 0;
        for (int t = 0; t < 60; t++) {
            q.step(1F / 60, 0);
            for (int i = 0; i < q.count; i++) if (q.held[i] == 0) fire++;
        }
        System.out.printf("Прежняя капля Spot: кубиков огня за секунду=%d, комков на полу=%d%n", fire, q.count);
        assertEquals(0, fire);
        assertEquals(1, q.count);
        assertEquals(0, q.rise[0]);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void wallFuelSlidesFallsLandsAndBurnsOnServer(int kind) {
        int watch = FireBlockWatch.server;
        try {
            for (boolean hanging : new boolean[] {false, true}) {
                Probe world = new Probe(hanging ? 1 : 0);
                FireLumps.State state = new FireLumps.State();
                FireLumps.lie(world, state, null, kind, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
                FireLumps.Lump lump = state.lumps.values().iterator().next();
                int id = lump.id;
                boolean slid = false, flew = false;
                for (int t = 0; t < 250 && (lump.face != Direction.UP.ordinal() || lump.falling); t++) {
                    world.tick++;
                    if (lump.falling) FireLumps.fall(world, state, lump);
                    else FireLumps.lying(world, state, lump);
                    slid |= lump.sliding;
                    flew |= lump.falling && !lump.sliding;
                    assertTrue(state.lumps.containsKey(id), "Топливо исчезло по дороге со стены на пол");
                }
                assertTrue(slid, "Нет серверного стекания");
                if (hanging) assertTrue(flew, "Нет отрыва от нависающей стены");
                assertFalse(lump.falling);
                assertEquals(Direction.UP.ordinal(), lump.face);
                assertEquals(0, lump.y, 1e-6);
                assertEquals(StickyFuel.LIFE[kind], lump.life, "Срок жизни как у обычного лежащего комка");
                assertEquals(1, state.lying);
                assertEquals(watch + 1, FireBlockWatch.server);
                assertEquals(1, state.byChunk.get(lump.chunk).size());
                assertTrue(state.events.stream().anyMatch(e -> e.type() == FireLumpsPayload.SLIDING));
                assertTrue(state.events.stream().anyMatch(e -> e.type() == FireLumpsPayload.LANDED && e.id() == id && e.face() == 1));
                for (int t = 0; t < FireLumps.BURN; t++) FireLumps.lying(world, state, lump);
                assertTrue(world.burns > 0, "Комок под стеной не вызывает серверный поджог");
                assertEquals(kind == 0 ? FireLumps.NTM_FIRE : FireLumps.NTM_BALEFIRE, world.strength);
                assertTrue(world.lastBurn.contains(lump.x, 0.1, lump.z));
                System.out.printf("Сервер: топливо=%d, навес=%s, пол y=%.2f, поджог=%d, срок=%d тиков%n",
                        kind, hanging, lump.y, world.strength, StickyFuel.LIFE[kind]);
                // Истечение срока освобождает индекс опоры и счётчик наблюдения за блоками.
                for (int t = 0; t < StickyFuel.LIFE[kind]; t++) {
                    if (!state.lumps.containsKey(id)) break;
                    FireLumps.lying(world, state, lump);
                }
                assertTrue(state.lumps.isEmpty());
                assertTrue(state.byChunk.isEmpty());
                assertEquals(watch, FireBlockWatch.server);
            }
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @Test
    void slidingPacketCarriesWallFaceAndVelocity() {
        var event = new FireLumpsPayload.Event(FireLumpsPayload.SLIDING, 7, (byte) 0,
                0.5, 1.8, -0.03, 0, -0.015F, 0, (byte) 2);
        var b = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY);
        try {
            FireLumpsPayload.CODEC.encode(b, new FireLumpsPayload(List.of(event)));
            assertEquals(List.of(event), FireLumpsPayload.CODEC.decode(b).events());
        } finally {
            b.release();
        }
    }

    @Test
    void probeDoesNotCountInOrdinaryGame() {
        assertFalse(ParticleStandHooks.ON);
        FireDripProbe.sample(FireDripProbe.FLIGHT, 5);
        assertEquals(0, FireDripProbe.take()[0]);
    }

    private static final class Probe implements FireLumps.World {
        final int bottom;
        long tick;
        int burns, strength;
        AABB lastBurn;

        Probe(int bottom) { this.bottom = bottom; }
        public long time() { return tick; }
        public BlockHitResult clip(Vec3 from, Vec3 to) {
            if (to.y <= 0 && from.y > 0) {
                Vec3 at = from.lerp(to, from.y / (from.y - to.y));
                return new BlockHitResult(at, Direction.UP, BlockPos.containing(at.x, -1, at.z), false);
            }
            var wall = new AABB(0, bottom, 0, 1, 3, 1).clip(from, to);
            if (wall.isPresent()) return new BlockHitResult(wall.get(), Direction.NORTH, BlockPos.containing(0, wall.get().y, 0), false);
            return BlockHitResult.miss(to, Direction.DOWN, BlockPos.containing(to));
        }
        public boolean wet(Vec3 at, boolean rain) { return false; }
        public List<LivingEntity> mobs(AABB box, int owner) { return List.of(); }
        public EntityFireLingering fire(FireLumps.Lump lump) { return null; }
        public void burn(AABB box, int fire, int balefire) {
            // Зонд сущности, стоящей на полу под стеной, а не на самой стене.
            if (box.minY > 0.1) return;
            burns++;
            lastBurn = box;
            strength = Math.max(fire, balefire);
        }
    }
}
