package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ParticleStandHooks;
import acup.gunfeel.mixin.mc.MixinSodiumRebuilds;
import acup.gunfeel.smoke.client.SmokeRender;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

class FireReviewRegressionTest {
    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void packetsAreKeptOnlyWithoutIris(boolean iris) throws Exception {
        Field pack = field(SmokeRender.class, "irisPack"), checked = field(SmokeRender.class, "irisChecked");
        boolean previousPack = pack.getBoolean(null);
        long previousChecked = checked.getLong(null);
        try {
            VoxelFire.clear();
            // Iris's answer put in as already asked: no GPU nor shader pack needed
            pack.setBoolean(null, iris);
            checked.setLong(null, System.currentTimeMillis() + 60_000);
            for (int id = 100; id < 200; id++)
                VoxelFire.stuck(new StickyFuelPayload(id, new byte[StickyFuelPayload.BYTES], List.of()));
            var stuck = (Int2ObjectOpenHashMap<?>) field(VoxelFire.class, "STUCK").get(null);
            assertEquals(iris ? 0 : 100, stuck.size(), "с Iris записи не копятся, без Iris комки сохраняются");
            for (int id = 100; id < 200; id++) VoxelFire.stuck(new StickyFuelPayload(id, new byte[0], List.of()));
            assertEquals(0, stuck.size(), "сообщения об исчезновении комков по-прежнему удаляют записи");
        } finally {
            pack.setBoolean(null, previousPack);
            checked.setLong(null, previousChecked);
            VoxelFire.clear();
        }
    }

    @Test
    void playerSpawnsDoNotCountStandBirths() {
        assertFalse(ParticleStandHooks.ON);
        long before = CpuCubes.BORN[FireCubes.BALEFIRE];
        try {
            CpuCubes cubes = new CpuCubes(2, 0);
            assertTrue(cubes.spawn(0, 0, 0, 0, 0, 0, 1, -1, FireCubes.BALEFIRE, 0, 1, 0, 0));
            assertEquals(1, cubes.count(), "обычное создание кубика сохраняется");
            assertEquals(before, CpuCubes.BORN[FireCubes.BALEFIRE]);
        } finally {
            CpuCubes.BORN[FireCubes.BALEFIRE] = before;
        }
    }

    @Test
    void playerRebuildsDoNotCountStandRebuilds() throws Exception {
        assertFalse(ParticleStandHooks.ON);
        long before = FireBlockLight.rebuilds;
        var count = MixinSodiumRebuilds.class.getDeclaredMethod("gunfeel$count", int.class, int.class, int.class, boolean.class, CallbackInfo.class);
        count.setAccessible(true);
        try {
            count.invoke(new MixinSodiumRebuilds() {}, 0, 0, 0, false, new CallbackInfo("scheduleRebuild", false));
            assertEquals(before, FireBlockLight.rebuilds);
        } finally {
            FireBlockLight.rebuilds = before;
        }
    }
}
