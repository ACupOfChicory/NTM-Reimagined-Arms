package acup.gunfeel;

import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeFuzeItem.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.GrenadeUniversalItem;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import acup.gunfeel.ai.AiLean;
import acup.gunfeel.ai.AiPose;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;

// One blast at a player as they stand and lie, with their pose known to the server and without, from the side and from
// behind: the one door takes the same HP. A wall that hides a part of the body takes a share off, and one that hides all
// of it everything. NTM looks from a block above the blast too and is told by an eighth of the body: a wall a block high
// hides nobody from it.
final class BlastPoseCheck {
    private BlastPoseCheck() {
    }

    /** from the middle of the target to the blast: a wall fits in between, clear of the target */
    private static final double AWAY = 2.7;

    private enum Wall {
        NONE(0, .1), OVER(0, 1.6), LOW(2, 1.6), WHOLE(3, .1);

        final int high;
        /** the blast, blocks over the floor */
        final double blast;

        Wall(int high, double blast) {
            this.high = high;
            this.blast = blast;
        }
    }

    private record Scene(boolean lies, boolean posed, boolean behind, Wall wall) {
        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s, %s, %s, wall %s", lies ? "lying" : "standing", posed ? "with a pose" : "without", behind ? "from behind" : "from the side", wall);
        }
    }

    private static final Map<Scene, Double> LOST = new HashMap<>();

    private static void wall(int high, boolean built) {
        BlockPos at = HurtTableCheck.target.blockPosition();
        for (int z = -3; z <= 3; z++) for (int y = 0; y < high; y++)
            HurtTableCheck.level.setBlockAndUpdate(at.offset(2, y, z), (built ? Blocks.OBSIDIAN : Blocks.AIR).defaultBlockState());
    }

    private static void stance(boolean lies) {
        var target = HurtTableCheck.target;
        // the player's own tick would stand them up again
        target.setForcedPose(lies ? Pose.SWIMMING : null);
        target.setPose(lies ? Pose.SWIMMING : Pose.STANDING);
    }

    private static void go(Scene s) {
        var target = HurtTableCheck.target;
        var kit = HurtTableCheck.kit("bare");
        SuitCheck.wear(target, kit, true);
        SuitCheck.fresh(kit);
        stance(s.lies());
        if (target.getBbHeight() > 1 == s.lies()) BlastCheck.check(s + ": the body", false, "high " + target.getBbHeight());
        target.setYBodyRot(180F);
        ModelHits.clear(HurtTableCheck.level);
        if (s.posed()) ModelHits.put(HurtTableCheck.level, target, target.yBodyRot, AiLean.boxes(s.lies() ? AiPose.PRONE : AiPose.STAND, true, 0F, target.yBodyRot));
        if (ModelHits.hasPose(target) != s.posed()) BlastCheck.check(s + ": the pose", false, s.posed() ? "not taken" : "still there");
        wall(s.wall().high, true);
        var g = new GrenadeUniversalEntity(HurtTableCheck.level, HurtTableCheck.gunner,
                GrenadeUniversalItem.make(EnumGrenadeShell.FRAG, EnumGrenadeFilling.HE, EnumGrenadeFuze.S3, null));
        g.setPos(target.getX() + (s.behind() ? 0 : AWAY), target.getY() + s.wall().blast, target.getZ() + (s.behind() ? AWAY : 0));
        g.explode();
    }

    private static void scene(List<Runnable> steps, Scene s) {
        steps.add(() -> go(s));
        steps.add(() -> {
        });
        steps.add(() -> {
            LOST.put(s, 100D - HurtTableCheck.target.getHealth());
            wall(s.wall().high, false);
        });
        for (int i = 0; i < 25; i++) steps.add(() -> {
        });
    }

    private static void same(Scene s, double want) {
        double got = LOST.get(s);
        BlastCheck.check("a blast at one " + s, Math.abs(want - got) <= .01, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got));
    }

    static void plan(List<Runnable> steps) {
        boolean[] both = {false, true};
        for (Wall wall : Wall.values()) for (boolean lies : both) for (boolean posed : both) {
            scene(steps, new Scene(lies, posed, false, wall));
            if (wall == Wall.NONE) scene(steps, new Scene(lies, posed, true, wall));
        }
        steps.add(() -> {
            stance(false);
            ModelHits.clear(HurtTableCheck.level);
            double open = LOST.get(new Scene(false, false, false, Wall.NONE));
            BlastCheck.check("a blast in the open", open > 1 && open < 17, String.format(Locale.ROOT, "%.3f", open));
            LOST.keySet().stream().filter(s -> s.wall() == Wall.NONE).forEach(s -> same(s, open));
            double over = LOST.get(new Scene(false, false, false, Wall.OVER));
            same(new Scene(false, true, false, Wall.OVER), over);
            double low = LOST.get(new Scene(false, false, false, Wall.LOW)), lying = LOST.get(new Scene(true, false, false, Wall.LOW));
            same(new Scene(false, true, false, Wall.LOW), low);
            same(new Scene(true, true, false, Wall.LOW), lying);
            BlastCheck.check("a low wall takes its share off", low > 0 && low < .9 * over && lying < low, String.format(Locale.ROOT, "open %.3f, standing %.3f, lying %.3f", over, low, lying));
            LOST.keySet().stream().filter(s -> s.wall() == Wall.WHOLE).forEach(s -> same(s, 0));
        });
    }
}
