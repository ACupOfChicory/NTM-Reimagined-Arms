package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.ArrayList;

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

/** Real flame emitters and server drops, without a window or a game world. */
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
        // The exact kind of cube previously emitted by Spot and VoxelFire.walls.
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
    void wallStaysWhileItsDropSlidesFallsLandsAndBurns(int kind) {
        int watch = FireBlockWatch.server;
        try {
            for (boolean hanging : new boolean[] {false, true}) {
                Probe world = new Probe(hanging ? 1 : 0);
                FireLumps.State state = new FireLumps.State();
                FireLumps.lie(world, state, null, kind, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
                FireLumps.Lump wall = state.lumps.values().iterator().next(), lump = null;
                int born = -1, eventsAtTwoSeconds = -1;
                boolean slid = false, flew = false;
                for (int t = 0; t < 150; t++) {
                    tick(world, state);
                    assertTrue(state.lumps.containsKey(wall.id), "Исходный комок исчез со стены");
                    assertFalse(wall.falling);
                    assertEquals(0.5, wall.x, 0);
                    assertEquals(1.8, wall.y, 0);
                    assertEquals(-0.03, wall.z, 0);
                    if (lump == null) {
                        for (FireLumps.Lump d : state.lumps.values()) if (d.id != wall.id) { lump = d; born = t; break; }
                    }
                    if (lump == null) continue;
                    assertTrue(state.lumps.containsKey(lump.id), "Капля исчезла по дороге со стены на пол");
                    slid |= lump.sliding;
                    flew |= lump.falling && !lump.sliding;
                    if (t - born == 40) eventsAtTwoSeconds = events(state, lump.id);
                    if (!lump.falling && t - born >= 40) break;
                }
                assertTrue(lump != null);
                assertTrue(born + 1 >= 10 && born + 1 <= 40, "Первая капля должна родиться через 0,5–2 с");
                assertTrue(slid, "Нет серверного стекания");
                if (hanging) assertTrue(flew, "Нет отрыва от нависающей стены");
                assertFalse(lump.falling);
                assertEquals(Direction.UP.ordinal(), lump.face);
                assertEquals(0, lump.y, 1e-6);
                assertTrue(lump.life > 0 && lump.life <= StickyFuel.LIFE[kind]);
                assertEquals(state.lying, FireBlockWatch.server - watch);
                int id = lump.id;
                assertTrue(state.byChunk.get(lump.chunk).contains(id));
                assertTrue(state.events.stream().anyMatch(e -> e.type() == FireLumpsPayload.LANDED && e.id() == id && e.face() == 1));
                assertTrue(eventsAtTwoSeconds > 0 && eventsAtTwoSeconds <= 4, "За 2 с на каплю должно быть не более 4 событий");
                assertTrue(events(state, id) <= (hanging ? 3 : 2), "Передаются только смены состояния");
                for (int t = 0; t < FireLumps.BURN; t++) FireLumps.lying(world, state, lump);
                assertTrue(world.burns > 0, "Комок под стеной не вызывает серверный поджог");
                assertEquals(kind == 0 ? FireLumps.NTM_FIRE : FireLumps.NTM_BALEFIRE, world.strength);
                assertTrue(world.lastBurn.contains(lump.x, 0.1, lump.z));
                System.out.printf("Сервер: топливо=%d, навес=%s, стена y=%.2f, капля y=%.2f, поджог=%d, событий/2с=%d, до пола=%d%n",
                        kind, hanging, wall.y, lump.y, world.strength, eventsAtTwoSeconds, events(state, id));
                // Expiry releases the support index and the block watch count, including any second drop.
                for (int t = 0; t < StickyFuel.LIFE[kind] * 3; t++) tick(world, state);
                assertTrue(wall.drips >= 1 && wall.drips <= 2);
                assertTrue(state.lumps.isEmpty());
                assertTrue(state.byChunk.isEmpty());
                assertEquals(watch, FireBlockWatch.server);
            }
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @Test
    void aLumpAndItsDripsKeepThePairAndTheShooterTheyCameFrom() {
        int watch = FireBlockWatch.server;
        try {
            Probe world = new Probe(1);
            FireLumps.State state = new FireLumps.State();
            FireLumps.Lump wall = FireLumps.lie(world, state, null, 1, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
            wall.pair = "flamer.flame_balefire";
            wall.shooter = 7;
            while (wall.drips == 0) FireLumps.lying(world, state, wall);
            FireLumps.Lump drop = state.lumps.values().stream().filter(l -> l != wall).findFirst().orElseThrow();
            assertEquals(wall.pair, drop.pair);
            assertEquals(7, drop.shooter);
            for (int t = 0; t < 100; t++) tick(world, state);
            assertTrue(world.burns > 0);
            assertEquals("flamer.flame_balefire 7", world.lit, "what stands in it burns by the lump's own pair");
            // another gun's drop landing on it: the lump is that one's now
            FireLumps.Lump other = new FireLumps.Lump();
            other.id = -1;
            other.kind = 1;
            other.falling = true;
            other.pair = "flamer_topaz.flame_topaz_balefire";
            other.shooter = 9;
            state.lumps.put(other.id, other);
            assertEquals(drop, FireLumps.lie(world, state, other, 1, drop.x, drop.y, drop.z, new BlockPos(0, -1, 0), Direction.UP));
            assertEquals(other.pair, drop.pair);
            assertEquals(9, drop.shooter);
            // fuel of no pair (a turret's) on it: still the pair's
            FireLumps.Lump none = new FireLumps.Lump();
            none.id = -2;
            none.kind = 1;
            none.falling = true;
            state.lumps.put(none.id, none);
            assertEquals(drop, FireLumps.lie(world, state, none, 1, drop.x, drop.y, drop.z, new BlockPos(0, -1, 0), Direction.UP));
            assertEquals(other.pair, drop.pair);
            assertEquals(9, drop.shooter);
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    private static int events(FireLumps.State state, int id) {
        return (int) state.events.stream().filter(e -> e.id() == id).count();
    }

    private static void tick(Probe world, FireLumps.State state) {
        world.tick++;
        for (FireLumps.Lump l : new ArrayList<>(state.lumps.values())) {
            if (!state.lumps.containsKey(l.id)) continue;
            if (l.falling) FireLumps.fall(world, state, l);
            else FireLumps.lying(world, state, l);
        }
    }

    @Test
    void wallDropsRespectTheLevelLimitAndLifetimeAllowance() {
        int watch = FireBlockWatch.server;
        try {
            Probe world = new Probe(1);
            FireLumps.State state = new FireLumps.State();
            FireLumps.lie(world, state, null, 0, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
            FireLumps.Lump wall = state.lumps.values().iterator().next();
            for (int i = 1; i < FireLumps.MOST; i++) {
                FireLumps.Lump d = new FireLumps.Lump();
                d.id = -i;
                d.falling = true;
                state.lumps.put(d.id, d);
            }
            for (int i = 0; i < 80; i++) FireLumps.lying(world, state, wall);
            assertEquals(FireLumps.MOST, state.lumps.size());
            assertEquals(0, wall.drips, "При заполненном уровне капли не рождаются");
            state.lumps.remove(-1);
            FireLumps.lying(world, state, wall);
            assertEquals(FireLumps.MOST, state.lumps.size());
            assertEquals(1, wall.drips);
            state.lumps.values().removeIf(d -> d != wall);
            for (int i = 0; i < 4; i++) {
                FireLumps.lie(world, state, null, 0, wall.x, wall.y, wall.z, new BlockPos(0, 1, 0), Direction.NORTH);
                for (int t = 0; t < 100; t++) FireLumps.lying(world, state, wall);
            }
            assertTrue(wall.drips >= 1 && wall.drips <= 2, "Попадания не возобновляют лимит капель");
            assertEquals(1 + wall.drips, state.events.stream().filter(e -> e.type() != FireLumpsPayload.GONE).count());
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {30, 60, 144})
    void clientPredictsTheSameSlideDetachmentAndFall(int fps) {
        int watch = FireBlockWatch.server;
        try {
            Probe world = new Probe(1);
            FireLumps.State state = new FireLumps.State();
            FireLumps.Lump server = new FireLumps.Lump();
            server.id = 1;
            server.x = 0.5; server.y = 1.8; server.z = -0.03;
            server.face = Direction.NORTH.ordinal();
            server.sliding = server.falling = server.drop = true;
            server.life = StickyFuel.LIFE[0];
            server.vy = FireLumpsMotion.SLIDE_START;
            state.lumps.put(server.id, server);
            VoxelFire.Lump client = new VoxelFire.Lump();
            VoxelFire.lumpEvent(client, new FireLumpsPayload.Event(FireLumpsPayload.SLIDING, 1, (byte) 0,
                    server.x, server.y, server.z, 0, (float) server.vy, 0, (byte) server.face), true);
            // No further packets: a full prediction of the wall's end and the floor.
            for (int second = 0; second < 3; second++) {
                for (int t = 0; t < 20; t++) {
                    if (server.falling) FireLumps.fall(world, state, server);
                    else FireLumps.lying(world, state, server);
                }
                for (int f = 0; f < fps; f++) VoxelFire.lumpAdvance(client, 1F / fps, world::clip);
                assertEquals(server.x, client.x, 1e-5);
                assertEquals(server.y, client.y, 1e-5);
                assertEquals(server.z, client.z, 1e-5);
                assertEquals(server.face, client.face);
                assertEquals(server.sliding, client.sliding);
            }
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @Test
    void aFallingDropSendsOnlyItsDetachmentForTwoSeconds() {
        int watch = FireBlockWatch.server;
        try {
            Probe world = new Probe(1) {
                public BlockHitResult clip(Vec3 from, Vec3 to) {
                    return BlockHitResult.miss(to, Direction.DOWN, BlockPos.containing(to));
                }
            };
            FireLumps.State state = new FireLumps.State();
            FireLumps.lie(world, state, null, 0, 0.5, 100, -0.03, new BlockPos(0, 100, 0), Direction.NORTH);
            FireLumps.Lump wall = state.lumps.values().iterator().next();
            while (wall.drips == 0) FireLumps.lying(world, state, wall);
            FireLumps.Lump drop = state.lumps.values().stream().filter(l -> l != wall).findFirst().orElseThrow();
            for (int t = 0; t < 40; t++) FireLumps.fall(world, state, drop);
            assertTrue(drop.falling && !drop.sliding);
            assertEquals(100 + FireLumpsMotion.SLIDE_START * 40 - FireLumpsMotion.GRAVITY * 40 * 41 / 2, drop.y, 1e-8);
            assertEquals(2, events(state, drop.id), "Только рождение со стеканием и отрыв, без потока координат");
            System.out.printf("Свободное падение: событий на каплю за 2 с=%d%n", events(state, drop.id));
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @Test
    void aWallGoesOutWithItsNtmFireWithoutTakingItsDrop() {
        int watch = FireBlockWatch.server;
        try {
            Probe world = new Probe(1);
            FireLumps.State state = new FireLumps.State();
            FireLumps.lie(world, state, null, 0, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
            FireLumps.Lump wall = state.lumps.values().iterator().next();
            while (wall.drips == 0) FireLumps.lying(world, state, wall);
            FireLumps.Lump drop = state.lumps.values().stream().filter(l -> l != wall).findFirst().orElseThrow();
            // The fire had been found before, but the next lookup no longer finds it.
            wall.hadFire = true;
            wall.age = FireLumps.LOOK - 1;
            FireLumps.lying(world, state, wall);
            assertFalse(state.lumps.containsKey(wall.id));
            assertTrue(state.events.stream().anyMatch(e -> e.id() == wall.id && e.type() == FireLumpsPayload.GONE));
            for (int t = 0; t < 100; t++) tick(world, state);
            assertTrue(state.lumps.containsKey(drop.id));
            assertFalse(drop.falling);
            assertTrue(world.burns > 0, "Упавшая капля продолжает жечь после погасания стены");
        } finally {
            FireBlockWatch.server = watch;
        }
    }

    @Test
    void stateCorrectionKeepsItsFirstPlaceAndEasesInPointTwoSeconds() {
        VoxelFire.Lump client = new VoxelFire.Lump();
        client.x = 0.5; client.y = 0.35; client.z = -0.03;
        var landed = new FireLumpsPayload.Event(FireLumpsPayload.LANDED, 9, (byte) 0,
                0.5, 0, -0.03, 0, 0, 0, (byte) 1);
        VoxelFire.lumpEvent(client, landed, false);
        assertEquals(0.35, client.y, 0, "Событие не должно мгновенно менять видимое положение");
        for (int f = 0; f < 12; f++) {
            double before = client.y;
            VoxelFire.lumpAdvance(client, 1F / 60, new Probe(1)::clip);
            assertTrue(Math.abs(client.y - before) <= 0.1 + 1e-8);
        }
        assertEquals(0, client.y, 1e-6, "Поправка сходится за 0,2 с");
        client.y = 4;
        VoxelFire.lumpEvent(client, landed, false);
        VoxelFire.lumpAdvance(client, 1F / 30, new Probe(1)::clip);
        assertEquals(3.9, client.y, 1e-8, "Большая поправка ограничена 0,1 блока за кадр");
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

    private static class Probe implements FireLumps.World {
        final int bottom;
        long tick;
        int burns, strength;
        AABB lastBurn;
        String lit;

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
        public void burn(AABB box, int fire, int balefire, String pair, int shooter) {
            lit = pair + " " + shooter;
            burn(box, fire, balefire);
        }
        public void burn(AABB box, int fire, int balefire) {
            // A target standing on the floor below the wall.
            if (box.minY > 0.1) return;
            burns++;
            lastBurn = box;
            strength = Math.max(fire, balefire);
        }
    }
}
