package acup.gunfeel;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.lwjgl.glfw.GLFW;

import acup.gunfeel.fire.FireKeys;
import acup.gunfeel.fire.VoxelFire;

// The editors in a dev client (-PeditorsSelfTest), now that only the dev runs have them: the gun editor's key (O) is
// in the controls with its name and opens the editor on a gun in hand; /gunfeel set and unset change the held gun's
// key in its file and back, and the player's /gunfeel commands (quality, status) are still there beside them; F10
// opens the fire's sliders and F9 switches the fire's look and back; the arms' preview is off with no editor open.
final class EditorsCheck {
    private static final String GUN = "hbm:gun_g3";
    private static final Deque<Runnable> TODO = new ArrayDeque<>();
    private static boolean started;

    private EditorsCheck() {
    }

    static void frame() {
        if (!started) {
            started = true;
            plan();
        }
        Runnable next = TODO.poll();
        if (next != null) next.run();
    }

    // the next step after ms milliseconds (a key's click is taken at the client's tick, not a frame)
    private static void pause(long ms) {
        TODO.add(new Runnable() {
            private long until;

            @Override
            public void run() {
                long now = System.nanoTime();
                if (until == 0L) until = now + ms * 1_000_000L;
                if (now < until) TODO.addFirst(this);
            }
        });
    }

    private static void plan() {
        Minecraft mc = Minecraft.getInstance();
        TODO.add(() -> {
            ClientSmoke.check(Arrays.asList(mc.options.keyMappings).contains(GunEditor.KEY), "клавиша редактора пушки в управлении");
            ClientSmoke.check(Language.getInstance().has(GunEditor.KEY.getName()), "у клавиши редактора есть название (" + Language.getInstance().getOrDefault(GunEditor.KEY.getName()) + ")");
            ClientSmoke.check(!Wiring.checks().armPreview(), "без редактора рук превью анимации выключено");
            var gun = BuiltInRegistries.ITEM.get(Identifier.parse(GUN)).orElseThrow().value();
            mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(gun));
            mc.gui.setScreen(null);
        });
        pause(500);
        TODO.add(() -> KeyMapping.click(GunEditor.KEY.getKey()));
        pause(500);
        TODO.add(() -> {
            ClientSmoke.check(mc.gui.screen() instanceof GunEditor, "клавиша O открыла редактор пушки: " + mc.gui.screen());
            mc.gui.setScreen(null);
        });
        pause(300);
        TODO.add(() -> {
            String before = Grips.overrides(GUN).get("walkSway");
            ClientSmoke.check(ClientCommandHandler.runCommand("gunfeel set walkSway 0"), "/gunfeel set выполнилась");
            ClientSmoke.check("0".equals(Grips.overrides(GUN).get("walkSway")), "/gunfeel set записала walkSway: " + Grips.overrides(GUN).get("walkSway"));
            ClientSmoke.check(ClientCommandHandler.runCommand("gunfeel unset walkSway"), "/gunfeel unset выполнилась");
            ClientSmoke.check(Grips.overrides(GUN).get("walkSway") == null, "/gunfeel unset убрала walkSway: " + Grips.overrides(GUN).get("walkSway"));
            if (before != null) Grips.put(GUN, "walkSway", before);
            ClientSmoke.check(ClientCommandHandler.runCommand("gunfeel settings"), "/gunfeel settings выполнилась");
            ClientSmoke.check(ClientCommandHandler.runCommand("gunfeel quality"), "/gunfeel quality на месте");
            ClientSmoke.check(ClientCommandHandler.runCommand("gunfeel status"), "/gunfeel status на месте");
        });
        TODO.add(() -> FireKeys.pressed(GLFW.GLFW_KEY_F10, GLFW.GLFW_PRESS));
        pause(300);
        TODO.add(() -> {
            ClientSmoke.check(mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("FireTuneScreen"), "F10 открыла настройку огня: " + mc.gui.screen());
            mc.gui.setScreen(null);
        });
        pause(300);
        TODO.add(() -> {
            String look = VoxelFire.look;
            FireKeys.pressed(GLFW.GLFW_KEY_F9, GLFW.GLFW_PRESS);
            String switched = VoxelFire.look;
            FireKeys.pressed(GLFW.GLFW_KEY_F9, GLFW.GLFW_PRESS);
            ClientSmoke.check(!switched.equals(look) && VoxelFire.look.equals(look), "F9 переключила вид огня и вернула: " + look + " → " + switched + " → " + VoxelFire.look);
        });
        TODO.add(ClientSmoke::finish);
    }
}
