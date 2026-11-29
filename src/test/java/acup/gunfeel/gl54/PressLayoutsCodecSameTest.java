package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.mojang.serialization.JsonOps;

// The actual saved format, through load -> remember/forget and follow selection -> save -> load, with random layouts.
class PressLayoutsCodecSameTest {
    @Test
    void layoutsSurviveLoadStoreSaveWithTheRealCodec() {
        Random r = new Random(540507);
        int remembered = 0, forgotten = 0;
        for (int scene = 0; scene < 2400; scene++) {
            List<List<String>> initial = new ArrayList<>();
            for (int i = r.nextInt(7); i > 0; i--) initial.add(MagWindowsContract.rounds(r, r.nextInt(8) + 1));
            var saved = PressLayouts.CODEC.encodeStart(JsonOps.INSTANCE, initial).getOrThrow();
            var loaded = List.copyOf(PressLayouts.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
            assertEquals(initial, loaded);
            int recipes = r.nextInt(100), selection = loaded.isEmpty() ? -1 : recipes + r.nextInt(loaded.size());
            var old = new MagWindowsContract.Press(loaded, selection, recipes);
            var core = new MagWindowsContract.Press(loaded, selection, recipes);
            var made = MagWindowsContract.rounds(r, r.nextInt(8) + 1);
            var next = PressLayouts.remember(loaded, made, List.of(List.of("he")));
            old.oldStore(next); core.store(next);
            MagWindowsContract.same(old, core);
            remembered++;
            int index = r.nextInt(next.size() + 2) - 1;
            var without = PressLayouts.forget(next, index);
            old.oldStore(without); core.store(without);
            MagWindowsContract.same(old, core);
            forgotten++;
            var encoded = PressLayouts.CODEC.encodeStart(JsonOps.INSTANCE, core.layouts).getOrThrow();
            var restored = PressLayouts.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
            assertEquals(old.layouts, restored);
            assertEquals(PressLayouts.CODEC.encodeStart(JsonOps.INSTANCE, old.layouts).getOrThrow(), encoded);
        }
        System.out.println("G5 CODEC remember=" + remembered + " forget=" + forgotten);
        assertTrue(remembered >= 2000);
        assertTrue(forgotten >= 2000);
    }
}
