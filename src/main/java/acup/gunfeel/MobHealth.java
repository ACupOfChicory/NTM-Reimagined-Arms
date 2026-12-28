package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The health the one balance gives a mob (MobHurtRule.health), as a modifier of its own on what NTM or the game gives:
 * a boss's grows with the players near it. The share of the health that is left stays the same through every change. The
 * modifier is saved with the mob: the game reads the health back only up to what the attributes allow by then.
 */
public final class MobHealth {
    private MobHealth() {
    }

    private static final Identifier HEALTH = Identifier.fromNamespaceAndPath("ntmgunfeel", "one_balance_health");
    private static final int EVERY = 20;

    // those in the loaded world the balance has health for; the server's thread alone
    private static final Set<LivingEntity> KEPT = Collections.newSetFromMap(new WeakHashMap<>());

    // the server's own numbers those in the world were looked up by
    private static String tuned = "";

    static void register() {
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (!(e.getLevel() instanceof ServerLevel) || !(e.getEntity() instanceof LivingEntity mob) || mob instanceof Player) return;
            String type = MobHurts.type(mob);
            if (!MobHurtRule.keeps(HurtNumbers.get(), type)) return;
            KEPT.add(mob);
            refresh(mob);
        });
        NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof LivingEntity mob) KEPT.remove(mob);
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (e.getServer().getTickCount() % EVERY != 0) return;
            // the server's files gave the balance other numbers: those already in the world too
            String now = HurtNumbers.tuned();
            if (!now.equals(tuned)) {
                tuned = now;
                for (ServerLevel level : e.getServer().getAllLevels()) for (var in : level.getAllEntities())
                    if (in instanceof LivingEntity mob && !(mob instanceof Player) && MobHurtRule.keeps(HurtNumbers.get(), MobHurts.type(mob))) KEPT.add(mob);
            }
            if (!KEPT.isEmpty()) new ArrayList<>(KEPT).forEach(MobHealth::refresh);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> KEPT.clear());
        NeoForge.EVENT_BUS.addListener(LivingHealEvent.class, MobHealth::heals);
    }

    /** {@code health} has the balance's part in it: the game's limit of 1024 is not for it (MixinHealthLimit) */
    public static boolean unlimited(AttributeInstance health) {
        return health.hasModifier(HEALTH) && health.getAttribute().value() == Attributes.MAX_HEALTH.value();
    }

    private static void refresh(LivingEntity mob) {
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health == null || !mob.isAlive()) return;
        AttributeModifier had = health.getModifier(HEALTH);
        double more = (HurtDoorBase.on() ? MobHurtRule.health(HurtNumbers.get(), MobHurts.type(mob), near(mob)) : 1) - 1;
        if (had == null ? more == 0 : had.amount() == more) return;
        float share = mob.getHealth() / mob.getMaxHealth();
        health.removeModifier(HEALTH);
        if (more != 0) health.addPermanentModifier(new AttributeModifier(HEALTH, more, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        mob.setHealth(mob.getMaxHealth() * share);
    }

    /** the players who fight {@code mob} or may: alive, near it, of those who can be hurt */
    private static int near(LivingEntity mob) {
        int players = 0;
        for (ServerPlayer p : ((ServerLevel) mob.level()).players())
            if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceToSqr(mob) <= MobHurtRule.NEAR * MobHurtRule.NEAR) players++;
        return players;
    }

    // a summoned Wither starts at a third and fills up by a fixed amount while nothing can hurt it: to the whole, as with
    // the game's health
    private static void heals(LivingHealEvent e) {
        if (!(e.getEntity() instanceof WitherBoss wither) || wither.level().isClientSide() || wither.getInvulnerableTicks() <= 0) return;
        AttributeInstance health = wither.getAttribute(Attributes.MAX_HEALTH);
        AttributeModifier ours = health == null ? null : health.getModifier(HEALTH);
        if (ours != null) e.setAmount((float) (e.getAmount() * (1 + ours.amount())));
    }
}
