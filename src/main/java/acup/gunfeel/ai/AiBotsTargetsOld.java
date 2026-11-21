package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * N07c's check (temporary): the former AiBots.targets word for word, run dry beside core's each time they are looked
 * up (AiN07cAlike), into a list of its own; its branches counted. Removed with the check.
 */
final class AiBotsTargetsOld {
    private AiBotsTargetsOld() {
    }

    static List<LivingEntity> targets(ServerLevel level, Collection<AiBot> bots) {
        AiN07cAlike a = AiBots.alike;
        List<LivingEntity> targets = new ArrayList<>();
        for (Player p : level.players()) {
            // alike: the branches counted
            if (!p.isAlive()) a.branch(AiN07cAlike.Branch.PLAYER_DEAD);
            else if (p.isSpectator()) a.branch(AiN07cAlike.Branch.SPECTATOR);
            else if (p.isCreative()) a.branch(AiN07cAlike.Branch.CREATIVE);
            if (p.isAlive() && !p.isSpectator() && !p.isCreative()) {
                a.branch(AiN07cAlike.Branch.PLAYER);
                targets.add(p);
            }
        }
        for (Entity e : level.getAllEntities()) {
            // alike: the branches counted
            if (e instanceof LivingEntity && e.entityTags().contains(AiBots.TARGET_TAG))
                a.branch(e instanceof Player ? AiN07cAlike.Branch.TAGGED_PLAYER : !e.isAlive() ? AiN07cAlike.Branch.TAGGED_DEAD : AiN07cAlike.Branch.TAGGED);
            if (e instanceof LivingEntity le && !(e instanceof Player) && le.isAlive() && e.entityTags().contains(AiBots.TARGET_TAG)) targets.add(le);
        }
        for (AiBot b : bots) {
            // alike: the branches counted
            if (!b.mob.isAlive()) a.branch(AiN07cAlike.Branch.BOT_DEAD);
            else if (b.mob.getTeam() == null) a.branch(AiN07cAlike.Branch.BOT_NO_TEAM);
            else a.branch(targets.contains(b.mob) ? AiN07cAlike.Branch.BOT_THERE : AiN07cAlike.Branch.BOT_ADDED);
            if (b.mob.isAlive() && b.mob.getTeam() != null && !targets.contains(b.mob)) targets.add(b.mob);
        }
        return targets;
    }
}
