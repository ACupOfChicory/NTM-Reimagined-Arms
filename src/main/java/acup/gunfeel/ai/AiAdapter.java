package acup.gunfeel.ai;

import java.util.List;
import java.util.function.Predicate;

import acup.gunfeel.McApi;
import acup.gunfeel.ai.pack.BotMark;
import acup.gunfeel.mixin.mc.MobGoalsAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * Puts a mob under the mob AI: every mob tagged {@value #TAG} (the /armsai spawn command tags its mobs; /tag works on
 * any mob with goals), each time it comes into a level (its goals are made again when its chunk loads). Its own
 * goals but swimming go (attacks, wandering, looking about, NTM's gun and digging goals), and so do the goals that
 * pick its target; one {@link AiGoal} drives it, and its legs walk as a player's ({@link AiMoveControl}). Doing it
 * twice changes nothing.
 */
public final class AiAdapter {
    public static final String TAG = "armsai";
    /** the rounds a mob carries besides its gun's, in magazines */
    static final int RESERVE_MAGS = 4;
    /** where the reserve is kept on the mob, so it lasts over a reload of the chunk */
    static final String AMMO_KEY = "armsaiAmmo";
    /** what it was made by (BotMark), on the mob */
    static final String MARK_KEY = "armsaiPack";
    /** on a mob that was left-handed before the AI took it */
    static final String LEFT_KEY = "armsaiLeft";

    private AiAdapter() {
    }

    public static void joined(Entity e) {
        if (!acup.gunfeel.compat.Feature.MOB_AI.on()) return;
        //? if >=26 {
        if (e instanceof Mob mob && e.level() instanceof ServerLevel && e.entityTags().contains(TAG) && AiRecruit.fits(mob)) adapt(mob);
        //?} else {
        /*if (e instanceof Mob mob && e.level() instanceof ServerLevel && e.getTags().contains(TAG) && AiRecruit.fits(mob)) adapt(mob);
        *///?}
    }

    public static AiBot adapt(Mob mob) {
        BotMark mark = BotMark.read(McApi.stringOr(mob.getPersistentData(), MARK_KEY, null));
        AiBot bot = AiBots.attach(mob, mark == null ? AiProfile.SOLDIER : mark.profile());
        if (mark != null) {
            bot.mark = mark;
            bot.side = mark.side();
            bot.skill(mark.skill());
        }
        // one that thinks with a Brain (a piglin): what it was at is dropped, and it is asked no more (MixinAiOwnMind)
        stopBrain(mob);
        strip(bot);
        var goals = ((MobGoalsAccess) mob).gunfeel$goals();
        boolean has = false;
        for (WrappedGoal w : goals.getAvailableGoals()) has |= w.getGoal() instanceof AiGoal a && a.bot == bot;
        if (!has) goals.addGoal(1, new AiGoal(bot));
        // one that cannot swim (NTM's test dummy has no goals of its own) learns to: else it sinks and drowns in water
        // over its head (AiWater); swimming takes the jump, the AI's goal the legs and the look
        boolean floats = false;
        for (WrappedGoal w : goals.getAvailableGoals()) floats |= w.getGoal() instanceof FloatGoal;
        if (!floats) {
            try {
                bot.floats = new FloatGoal(mob);
                goals.addGoal(0, bot.floats);
            } catch (IllegalArgumentException e) {
                // a navigation that does not float (a flyer's, a swimmer's): it moves as it does
            }
        }
        ((AiNavigation) mob.getNavigation()).gunfeel$setAiOwned(true);
        if (!(mob.getMoveControl() instanceof AiMoveControl)) {
            bot.ownMove = mob.getMoveControl();
            ((MobGoalsAccess) mob).gunfeel$setMoveControl(new AiMoveControl(mob));
        }
        // (a mob's own jump of its kind kept as it is: its legs then jump as the game has them)
        if (mob.getJumpControl().getClass() == net.minecraft.world.entity.ai.control.JumpControl.class) {
            bot.ownJump = mob.getJumpControl();
            ((MobGoalsAccess) mob).gunfeel$setJumpControl(new AiJumpControl(mob));
        }
        AiPose.put(mob);
        // some of the game's mobs are born left-handed; the pose layer holds the gun in the right hand (put back by AiRecruit.release)
        if (mob.isLeftHanded()) {
            mob.getPersistentData().putBoolean(LEFT_KEY, true);
            mob.setLeftHanded(false);
        }
        mob.setTarget(null);
        if (bot.brain == null) bot.brain = new AiSoldier();
        // the keys down as it was saved (its world closed, its chunk unloaded in a fight) are in the gun's item still
        bot.gunner.dropKeys();
        int kept = McApi.intOr(mob.getPersistentData(), AMMO_KEY, Integer.MIN_VALUE);
        if (kept != Integer.MIN_VALUE) {
            if (kept == AiAmmo.INFINITE) bot.gunner.ammo.setInfinite();
            else bot.gunner.ammo.set(kept);
        } else if (bot.gunner.ammo.reserve() == 0) {
            bot.gunner.ammo.give(bot.gunner.capacity() * RESERVE_MAGS);
        }
        AiRoles.restore(bot);
        int nades = McApi.intOr(mob.getPersistentData(), AiGrenades.STOCK_KEY, Integer.MIN_VALUE);
        bot.grenades = nades != Integer.MIN_VALUE ? nades : AiGrenades.stock();
        if (nades == Integer.MIN_VALUE) keepGrenades(bot);
        int smokes = McApi.intOr(mob.getPersistentData(), AiSmoke.STOCK_KEY, Integer.MIN_VALUE);
        bot.smokes = smokes != Integer.MIN_VALUE ? smokes : AiSmoke.stock();
        if (smokes == Integer.MIN_VALUE) keepSmokes(bot);
        return bot;
    }

    /** the smoke grenades it has left, on the mob */
    static void keepSmokes(AiBot bot) {
        bot.mob.getPersistentData().putInt(AiSmoke.STOCK_KEY, bot.smokes);
    }

    /** the grenades it has left, on the mob */
    static void keepGrenades(AiBot bot) {
        bot.mob.getPersistentData().putInt(AiGrenades.STOCK_KEY, bot.grenades);
    }

    /**
     * takes away every goal but swimming and the AI's own, and every goal that picks a target. NTM gives a mob that
     * holds one of its guns a goal to shoot it when the mob loads, after this mod has taken the mob over: the level's
     * tick strips its AI mobs again once a second (never from a goal: a goal set must not change while it ticks).
     */
    static void strip(AiBot bot) {
        var mob = (MobGoalsAccess) bot.mob;
        var goals = mob.gunfeel$goals();
        if (goals.getAvailableGoals().size() > 2 || !mob.gunfeel$targets().getAvailableGoals().isEmpty()) {
            take(goals, bot.ownGoals, g -> !(g instanceof FloatGoal) && !(g instanceof AiGoal a && a.bot == bot));
            take(mob.gunfeel$targets(), bot.ownTargets, g -> true);
        }
    }

    /** these goals out of the mob's, kept for when it is let go (AiRecruit.release) */
    private static void take(GoalSelector from, List<WrappedGoal> kept, Predicate<Goal> which) {
        for (WrappedGoal w : from.getAvailableGoals()) {
            if (!which.test(w.getGoal())) continue;
            // (26.2 stops a goal as it is taken out, 1.21.1 does not)
            if (w.isRunning()) w.stop();
            kept.add(w);
        }
        from.removeAllGoals(which);
    }

    @SuppressWarnings("unchecked")
    private static void stopBrain(Mob mob) {
        ((Brain<Mob>) mob.getBrain()).stopAll((ServerLevel) mob.level(), mob);
    }

    /** the reserve as it is now, on the mob */
    static void keep(AiBot bot) {
        bot.mob.getPersistentData().putInt(AMMO_KEY, bot.gunner.ammo.reserve());
    }
}
