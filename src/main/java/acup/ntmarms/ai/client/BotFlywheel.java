package acup.ntmarms.ai.client;

//? if >=26 {
import java.util.Collections;
import java.util.Set;

import com.google.common.collect.MapMaker;

import acup.ntmarms.ai.AiPose;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
//?}

/**
 * CrankShaft draws vanilla's mobs itself (Vanillate), past the renderer and the model the bots' pose is put on. A mob
 * the AI drives is drawn by its renderer instead, as NTM's FBI agent is: MixinBotVisualizer gives Flywheel no visual for
 * one, and here the visual it already has is taken off as the mob becomes a bot, and given back once it is let go.
 */
public final class BotFlywheel {
    private BotFlywheel() {
    }

    //? if >=26 {
    private static final boolean PRESENT = present();
    // the mobs whose visual was taken off, themselves (an Entity equals any other of its id)
    private static final Set<Entity> TAKEN = Collections.newSetFromMap(new MapMaker().weakKeys().makeMap());

    private static boolean present() {
        try {
            Class.forName("dev.engine_room.flywheel.api.visualization.VisualizationManager", false, BotFlywheel.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static {
        // a mob let go is Flywheel's again, so its renderer is never asked for it: looked for here
        if (PRESENT) NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> giveBack());
    }

    /** whether the renderer draws it and Flywheel must not: a mob the AI drives, and one let go until Flywheel has it back */
    public static boolean drawnByRenderer(Entity e) {
        return e instanceof LivingEntity living && AiPose.bot(living) || !TAKEN.isEmpty() && TAKEN.contains(e);
    }

    /** each frame a bot is drawn by its renderer; from any thread (Flywheel queues it for its next frame) */
    static void taken(LivingEntity mob) {
        if (PRESENT && AiPose.bot(mob) && TAKEN.add(mob)) Visuals.remove(mob);
    }

    private static void giveBack() {
        if (TAKEN.isEmpty()) return;
        for (Entity e : TAKEN) {
            if (!e.isRemoved() && e instanceof LivingEntity living && AiPose.bot(living)) continue;
            TAKEN.remove(e);
            // NTM's own two are drawn with the poses still: they go on from how they stand
            if (!(e instanceof Mob mob && BotAnimation.animated(mob))) BotAnimator.forget(e);
            if (!e.isRemoved()) Visuals.add(e);
        }
    }

    /** apart: loaded only with Flywheel there */
    private static final class Visuals {
        static void remove(Entity mob) {
            VisualizationManager of = VisualizationManager.get(mob.level());
            if (of != null) of.entities().queueRemove(mob);
        }

        /** taken only if Flywheel draws its kind */
        static void add(Entity mob) {
            VisualizationManager of = VisualizationManager.get(mob.level());
            if (of != null) of.entities().queueAdd(mob);
        }
    }
    //?} else {
    /*// 1.21.1: Flywheel (in DE) draws none of vanilla's mobs
    static void taken(net.minecraft.world.entity.LivingEntity mob) {
    }
    *///?}
}
