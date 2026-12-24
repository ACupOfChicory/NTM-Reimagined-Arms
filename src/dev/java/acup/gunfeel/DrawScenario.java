package acup.gunfeel;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;

// Guns drawn as a player draws them (runCheckClient -Ptrace -Pscenario=draws -PscenarioGuns=<id,...>): new ones in the
// hotbar, taken by a change of slot, so NTM itself starts the draw when its packet comes. In real time, not frame by
// frame as TraceScenario: how long the gun is seen before its draw begins is a part of what is looked at.
// The first of the list is the gun changed from; every other one is drawn from an empty hand for the first time, then
// again, then from the first gun. Parts of the trace: first, again, change.
final class DrawScenario {
    private static final long HELD = 1_600_000_000L, BETWEEN = 700_000_000L;

    // a slot taken; the part of the trace it is, or null: a change nothing is written of
    private record Step(int slot, String part) {
    }

    private static final List<Item> guns = new ArrayList<>();
    private static final List<Step> steps = new ArrayList<>();
    private static int step;
    private static long since, origin;
    private static volatile boolean given;
    private static boolean done;

    private DrawScenario() {
    }

    static void start(List<Item> list) {
        guns.addAll(list);
        // slot 0 stays empty, the guns are in the ones after it
        for (int g = 1; g < guns.size() && g < 8; g++) {
            steps.add(new Step(0, null));
            steps.add(new Step(g + 1, "first"));
            steps.add(new Step(0, null));
            steps.add(new Step(g + 1, "again"));
            steps.add(new Step(1, null));
            steps.add(new Step(g + 1, "change"));
        }
        origin = System.nanoTime();
        Trace.client(() -> (System.nanoTime() - origin) / 50_000_000L, () -> (System.nanoTime() - origin) % 50_000_000L / 5e7);
        GunClock.use(System::nanoTime);
        Trace.scenario = true;
        Trace.recording = false;
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(server.overworld(), 8.5, 110, 8.5, java.util.Set.of(), 0, 0, false);
            p.getInventory().clearContent();
            for (int g = 0; g < guns.size() && g < 8; g++) p.getInventory().setItem(g + 1, new ItemStack(guns.get(g)));
            given = true;
        });
        step = -1;
        since = System.nanoTime();
    }

    static void frame() {
        var player = Minecraft.getInstance().player;
        if (done || player == null) return;
        long now = System.nanoTime();
        if (step < 0) {
            player.getInventory().setSelectedSlot(0);
            boolean here = given && player.getInventory().getItem(Math.min(guns.size(), 8)).getItem() == guns.get(Math.min(guns.size(), 8) - 1);
            if (!here) since = now;
            if (now - since > 2 * HELD) take(0, now);
            return;
        }
        if (now - since < (steps.get(step).part() == null ? BETWEEN : HELD)) return;
        Trace.recording = false;
        if (step + 1 < steps.size()) take(step + 1, now);
        else end();
    }

    // the game itself tells the server of the new slot, on its next tick
    private static void take(int next, long now) {
        step = next;
        since = now;
        Step s = steps.get(next);
        if (s.part() != null) {
            origin = now;
            Trace.recording = true;
            TestLog.c(-1, "segment", "gun", BuiltInRegistries.ITEM.getKey(guns.get(s.slot() - 1)), "part", s.part());
        }
        Minecraft.getInstance().player.getInventory().setSelectedSlot(s.slot());
    }

    private static void end() {
        done = true;
        Trace.recording = false;
        GunClock.use(null);
        ClientSmoke.check(guns.size() > 1, "сценарий draws: пушек достали " + (guns.size() - 1));
        ClientSmoke.finish();
    }
}
