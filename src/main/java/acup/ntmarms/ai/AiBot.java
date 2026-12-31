package acup.ntmarms.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.smoke.SmokeClouds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * One AI mob's mind: its profile, what it knows ({@link TargetMemory}) and the search cells it has looked into. Its
 * senses look around every profile.period ticks, spread over the ticks by the mob's id. Driven by the mob's own tick
 * (the Goal), so a mob in a chunk that does not tick thinks nothing.
 */
public final class AiBot extends AiBotBase {
    public final Mob mob;
    public final AiMover mover;
    public final AiGunner gunner;
    public final AiProne prone;
    /** running low past low cover (its brain asks it each tick) */
    public final AiStoop stoop = new AiStoop();
    /** a slide into cover, a roll under fire */
    public final AiDash dash = new AiDash();
    /** a supplier: the one it runs to with supplies, since when; no look for one in need before this tick */
    @Nullable AiBot supplyTo;
    /** its side's commander's order: an area to go to and look through (AiCommander), null: none */
    AiCommander.@Nullable Order order;
    /** the fallen supplier's stock it goes for (AiSupply) */
    AiSupply.@Nullable Left supplyFetch;
    /** the gun in its hands its role was worked out for (AiRoles.of) */
    net.minecraft.world.item.@Nullable Item roleFor;
    /** the mob's own goals, its legs' and its jump's control, taken away while the AI drives it; given back as it lets go (AiRecruit.release) */
    final List<net.minecraft.world.entity.ai.goal.WrappedGoal> ownGoals = new java.util.ArrayList<>(), ownTargets = new java.util.ArrayList<>();
    net.minecraft.world.entity.ai.control.@Nullable MoveControl ownMove;
    net.minecraft.world.entity.ai.control.@Nullable JumpControl ownJump;
    /** the swimming the AI taught it, null: it had its own */
    net.minecraft.world.entity.ai.goal.@Nullable FloatGoal floats;
    /** what it does with what it knows; null: it only senses (a stand drives it) */
    public @Nullable AiBrain brain;

    AiBot(Mob mob, AiProfile profile) {
        super(acup.ntmarms.EntityBody.of(mob), profile);
        this.mob = mob;
        this.mover = new AiMover(mob);
        this.gunner = new AiGunner(mob, new AiAmmo(0));
        this.prone = new AiProne(mob);
        // each its own place in the list, so a hundred do not all look at the same twelve
        this.scanFrom = mob.getId();
    }

    /** a look around now and then at the first n of targets (AiBotsBase.targets), the memory's clock always */
    public void tick(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, acup.ntmarms.host.Body[] targets, int n, long tick) {
        AiEntryBase.primedNoticed += sense(voxels, smoke, AiLean.STAFF, targets, n, tick);
    }

    /** the stands: a look around at these (AiBotBase.perceive) */
    public void perceive(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, List<LivingEntity> targets, long tick) {
        acup.ntmarms.host.Body[] t = new acup.ntmarms.host.Body[targets.size()];
        for (int i = 0; i < t.length; i++) t[i] = acup.ntmarms.EntityBody.of(targets.get(i));
        AiEntryBase.primedNoticed += perceive(voxels, smoke, AiLean.STAFF, t, t.length, tick);
    }

    @Override
    protected AiEntryBase.@Nullable Primed primed(long tick) {
        return AiEntry.primed(this, tick);
    }

    @Override
    public AiRole role() {
        return AiRoles.of(this);
    }

    @Override
    public @Nullable AiBrain brain() {
        return brain;
    }

    @Override
    public boolean marksman() {
        return AiMarksman.is(this);
    }

    @Override
    public boolean perched() {
        return AiMarksman.perched(this);
    }

    @Override
    public boolean atPerch() {
        return AiMarksman.there(this);
    }

    @Override
    public boolean grenadier() {
        return AiGrenadier.is(this);
    }

    @Override
    public @Nullable Object serverLevel() {
        return mob.level() instanceof net.minecraft.server.level.ServerLevel level ? level : null;
    }

    /** its level for core, made again only when its level is another */
    private acup.ntmarms.host.@Nullable WorldView world;
    private net.minecraft.world.level.@Nullable Level worldOf;

    @Override
    public acup.ntmarms.host.@Nullable WorldView world() {
        net.minecraft.world.level.Level level = mob.level();
        if (!(level instanceof net.minecraft.server.level.ServerLevel)) return null;
        if (level != worldOf) {
            world = acup.ntmarms.host.Worlds.of(level);
            worldOf = level;
        }
        return world;
    }

    @Override
    public AiMover mover() {
        return mover;
    }

    @Override
    public AiGunner gunner() {
        return gunner;
    }

    @Override
    public AiProne prone() {
        return prone;
    }

    @Override
    public AiStoop stoop() {
        return stoop;
    }

    @Override
    public AiDash dash() {
        return dash;
    }
}
