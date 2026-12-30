package acup.gunfeel.gas;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.extprop.LivingHazards;
import com.hbm.handler.ArmorUtil;
import com.hbm.handler.EquipmentProtections;
import com.hbm.hazard.Exposure;
import com.hbm.lib.ModDamageTypes;
import com.hbm.util.ArmorRegistry;
//? if <26 {
/*import com.hbm.handler.resistance.DamageResistanceHandler;
*///?}

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.GasBodies;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.mixin.mc.LivingEntityAccess;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The gases' work on the living on 26.2: {@link GasServerBase} decides (the concentration at a head, the protection,
 * {@link GasModel}'s step, what comes of it); here are the game's ends of it, the hooks the game calls and the
 * {@link Reads} that read and act on a living entity in its place. Callers outside (BalanceCheck, GasStand, ChemStand,
 * HurtNowPort, MixinGasCorrosion, MixinVanillaBack) call this class as before.
 */
public final class GasServer extends GasServerBase {
    static final Identifier SLOW_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "gas_slow");

    private GasServer() {
    }

    @Hook(HookPoint.GAS_FORGET)
    public static void forget(Level level) {
        GasServerBase.forget(level);
    }

    @Hook(HookPoint.GAS_FORGET)
    public static void forget(UUID player) {
        GasServerBase.forgetPlayer(player);
    }

    /** A thing that came into the world with a dose in it (loaded) is looked at again. */
    @Hook(HookPoint.GAS_LIVING)
    public static void joined(LivingEntity e) {
        if (e.level() instanceof ServerLevel level) GasServerBase.joined(level, EntityBody.of(e));
    }

    /** A player has a new body: its client is told what is in it now. */
    @Hook(HookPoint.GAS_LIVING)
    public static void respawned(ServerPlayer p) {
        GasServerBase.respawned(EntityBody.of(p));
    }

    public static GasState state(LivingEntity e) {
        return e.getData(GasAttach.STATE.get());
    }

    /** Once a level tick. */
    @Hook(HookPoint.GAS_SERVER_TICK)
    public static void tick(ServerLevel level) {
        GasServerBase.tick(level);
    }

    /** The stand (BalanceCheck, pass g4): {@link GasServerBase#standStep}. */
    public static void standStep(ServerLevel level, LivingEntity e, GasKind gas, float conc) {
        GasServerBase.standStep(level, EntityBody.of(e), gas, conc);
    }

    // the player whose hunger the game counts now; null: none. The server's thread only (the game counts it there alone)
    private static @Nullable Player hungry;

    /** The player whose hunger is counted from now on (MixinGasFoodHeal), null: none. Returns the one before. */
    @Hook(HookPoint.GAS_LIVING)
    public static @Nullable Player hungerOf(@Nullable Player p) {
        Player before = hungry;
        hungry = p;
        return before;
    }

    /**
     * Whether a heal of this one now is the full hunger bar's and a mustard dose shuts it (MixinGasHeal). An empty bar
     * heals nothing but hurts, and what the hurt sets off (NTM's bandaid in the armour) may heal.
     */
    @Hook(HookPoint.GAS_LIVING)
    public static boolean hungerShut(LivingEntity e) {
        Player p = hungry;
        return p != null && p == e && p.getFoodData().getFoodLevel() > 0 && noRegen(p);
    }

    /**
     * Whether natural healing is shut for this one (the mustard's dose is at its first level): the hunger bar's and the
     * peaceful world's (MixinGasFoodHeal, MixinGasPeacefulHeal). Asked where the game heals so, as {@link #regenerates}
     * is: its heal() and the event in it are the same for a potion of healing, a stimpak or a medkit, and those work.
     */
    @Hook(HookPoint.GAS_LIVING)
    public static boolean noRegen(LivingEntity e) {
        return GasServerBase.noRegen(EntityBody.of(e));
    }

    /** Whether the regeneration effect, whatever gave it, heals this one now (MixinGasRegeneration): slowly at a mustard dose. */
    @Hook(HookPoint.GAS_LIVING)
    public static boolean regenerates(LivingEntity e, float hp) {
        return GasServerBase.regenerates(EntityBody.of(e), hp);
    }

    /** Vanilla milk drunk: the phosgene dose by half. */
    @Hook(HookPoint.GAS_LIVING)
    public static void milk(LivingEntity e) {
        GasServerBase.milk(EntityBody.of(e));
    }

    /** A lump of the Nauseator has burst on this one. */
    public static void lump(LivingEntity e) {
        GasServerBase.lump(EntityBody.of(e));
    }

    /** The acid's corrosion on this one, 0 to GasRules.ACID_K_MAX (0 on a client: the armour is worked out on the server). */
    public static float corrosion(LivingEntity e) {
        return GasServerBase.corrosion(EntityBody.of(e));
    }

    /** NTM's hazard class of a gas's protection. */
    static Exposure hazard(GasProtection p) {
        return switch (p) {
            case GAS_LUNG -> Exposure.GAS_LUNG;
            case GAS_BLISTERING -> Exposure.GAS_BLISTERING;
        };
    }

    /** The share of the mask's filter left; 1 for a helmet that has none to wear. */
    public static float filterLeft(ItemStack head) {
        // 1.21.1: DE takes its ItemInstance, which its mixin puts on ItemStack
        //? if >=26 {
        if (!EquipmentProtections.isMask(head)) return 1F;
        ItemStack filter = ArmorUtil.getGasMaskFilter(head);
        //?} else {
        /*if (!EquipmentProtections.isMask((com.hbm.backport.ItemInstance) (Object) head)) return 1F;
        ItemStack filter = ArmorUtil.getGasMaskFilter((com.hbm.backport.ItemInstance) (Object) head);
        *///?}
        if (filter.isEmpty()) return 1F;
        int max = filter.getMaxDamage();
        return max <= 0 ? 1F : (float) (max - filter.getDamageValue()) / max;
    }

    /** The armour slots that leave the skin bare to acid (head, chest, legs, feet). */
    public static int bareSlots(LivingEntity e) {
        boolean[] present = new boolean[4], power = new boolean[4];
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            ItemStack a = e.getItemBySlot(slots[i]);
            present[i] = !a.isEmpty();
            //? if >=26 {
            power[i] = present[i] && ArmorSets.has(a.getItem());
            //?} else {
            /*power[i] = present[i] && DamageResistanceHandler.getSetResistanceContaining(a.getItem()) != null;
            *///?}
        }
        return GasModel.bareSlots(present, power);
    }

    private static LivingEntity living(Body b) {
        return (LivingEntity) EntityBody.entity(b);
    }

    /** The living for {@link GasServerBase} (Wiring): each method the game call the gases' tick made in its place. */
    public static final class Reads implements GasBodies {
        @Override
        public void near(Object level, double x0, double y0, double z0, double x1, double y1, double z1, List<Body> out) {
            for (LivingEntity e : ((Level) level).getEntitiesOfClass(LivingEntity.class, new AABB(x0, y0, z0, x1, y1, z1), e -> e.isAlive() && !e.isSpectator()))
                out.add(EntityBody.of(e));
        }

        // the spare and NTM's gas switch are core's (ChemCloudsBase.spares), through the 26.2 facade
        @Override public int spared(Object level, SmokeCloud cloud) {
            return ChemClouds.spares((ServerLevel) level, (SmokeClouds.Cloud) cloud);
        }

        @Override public long floorKey(Body b) { return living(b).blockPosition().asLong(); }
        @Override public boolean wetOrRain(Body b) { return living(b).isInWaterOrRain(); }
        @Override public GasState state(Body b) { return GasServer.state(living(b)); }
        @Override public @Nullable GasState existing(Body b) { return living(b).getExistingDataOrNull(GasAttach.STATE.get()); }

        @Override
        public void drop(Body b) {
            LivingEntity e = living(b);
            AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(SLOW_ID);
            e.removeData(GasAttach.STATE.get());
        }

        @Override public Object head(Body b) { return living(b).getItemBySlot(EquipmentSlot.HEAD); }
        @Override public boolean empty(Object stack) { return ((ItemStack) stack).isEmpty(); }
        @Override public boolean protects(Body b, GasProtection p) { return ArmorRegistry.hasProtection(living(b), EquipmentSlot.HEAD, hazard(p)); }
        @Override public boolean hazmat(Body b) { return ArmorUtil.checkForHazmat(living(b)); }
        @Override public float filterLeft(Object stack) { return GasServer.filterLeft((ItemStack) stack); }
        @Override public int bareSlots(Body b) { return GasServer.bareSlots(living(b)); }
        @Override public void wearFilter(Body b, int n) { ArmorUtil.damageGasMaskFilter(living(b), n); }

        @Override
        public void slow(Body b, float by) {
            AttributeInstance speed = living(b).getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.addOrUpdateTransientModifier(new AttributeModifier(SLOW_ID, -by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }

        @Override
        public void unslow(Body b) {
            AttributeInstance speed = living(b).getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(SLOW_ID) != null) speed.removeModifier(SLOW_ID);
        }

        // a fast swim is a sprint to the game: stopped here, the player would be told so and the swim would end
        @Override
        public void stopSprint(Body b) {
            LivingEntity e = living(b);
            if (!e.isSwimming()) e.setSprinting(false);
        }

        @Override
        public void refresh(Body b, int effect) {
            LivingEntity e = living(b);
            //? if >=26 {
            Holder<MobEffect> which = effect == NAUSEA ? MobEffects.NAUSEA : MobEffects.DARKNESS;
            //?} else {
            /*Holder<MobEffect> which = effect == NAUSEA ? MobEffects.CONFUSION : MobEffects.DARKNESS;
            *///?}
            MobEffectInstance now = e.getEffect(which);
            if (now == null || now.getDuration() < 60) e.addEffect(new MobEffectInstance(which, 100, 0, false, false, false));
        }

        @Override public void blackLung(Body b, int n) {
            //? if >=26 {
            LivingHazards.addBlackLung(living(b), n);
            //?} else {
            /*LivingHazards.incrementBlackLung(living(b), n);
            *///?}
        }
        @Override public boolean serverPlayer(Body b) { return EntityBody.entity(b) instanceof ServerPlayer; }

        @Override
        public void cough(Object level, Body b) {
            ServerPlayer sp = (ServerPlayer) EntityBody.entity(b);
            ServerLevel l = (ServerLevel) level;
            PacketDistributor.sendToPlayer(sp, new GasPayloads.Cough(GasRules.COUGH_TICKS, ReaimTimes.flag(GasRules.COUGH_AIM_KEY, true)));
            l.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.4F, 0.6F + l.getRandom().nextFloat() * 0.2F);
        }

        @Override public void smell(Body b) { ((ServerPlayer) EntityBody.entity(b)).sendSystemMessage(Component.translatable("gas.ntmgunfeel.phosgene_smell"), true); }

        @Override
        public void hurt(Object level, Body b, float hp) {
            ServerLevel l = (ServerLevel) level;
            LivingEntity e = living(b);
            var types = l.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
            Holder<DamageType> type = types.get(ModDamageTypes.CLOUD).map(h -> (Holder<DamageType>) h).orElseGet(() -> types.getOrThrow(net.minecraft.world.damagesource.DamageTypes.MAGIC));
            // the cooldown and the hurt it is of: in it the game lets in only what a hit has above that hurt, and a gas's
            // small one left there would let the next blow in nearly whole
            LivingEntityAccess last = (LivingEntityAccess) e;
            int cooldown = e.invulnerableTime;
            float lastHurt = last.gunfeel$lastHurt();
            e.invulnerableTime = 0;
            try {
                //? if >=26 {
                e.hurtServer(l, new DamageSource(type), hp);
                //?} else {
                /*e.hurt(new DamageSource(type), hp);
                *///?}
            } finally {
                e.invulnerableTime = cooldown;
                last.gunfeel$lastHurt(lastHurt);
            }
        }

        @Override
        public void send(Body b, float[] dose, float k, boolean noSprint) {
            PacketDistributor.sendToPlayer((ServerPlayer) EntityBody.entity(b), new GasPayloads.State(dose, k, noSprint));
        }
    }
}
