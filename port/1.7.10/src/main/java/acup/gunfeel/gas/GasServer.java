package acup.gunfeel.gas;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.extprop.HbmLivingProps;
import com.hbm.lib.ModDamageSource;
import com.hbm.util.ArmorRegistry;
import com.hbm.util.ArmorUtil;
import com.hbm.util.DamageResistanceHandler;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.GasBodies;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeClouds;
import api.hbm.item.IGasMask;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * The gases' work on the living on 1.7.10 (26.2: GasServer): {@link GasServerBase} decides (the concentration at a
 * head, the protection, {@link GasModel}'s step, what comes of it); here are the game's ends of it and the
 * {@link Reads} that read and act on a living entity in its place.
 */
public final class GasServer extends GasServerBase {
    /** the slowing's modifier (26.2: ntmgunfeel:gas_slow) */
    static final UUID SLOW_ID = UUID.nameUUIDFromBytes("ntmgunfeel:gas_slow".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    /** 1.7.10's armour slots of a living thing: 1 feet ... 4 head (0 is the hand) */
    private static final int HEAD = 4;

    private GasServer() {
    }

    public static void forget(World level) {
        GasServerBase.forget(level);
    }

    public static void forget(UUID player) {
        GasServerBase.forgetPlayer(player);
    }

    /** A thing that came into the world with a dose in it (loaded) is looked at again. */
    public static void joined(EntityLivingBase e) {
        if (e.worldObj instanceof WorldServer level) GasServerBase.joined(level, EntityBody.of(e));
    }

    public static GasState state(EntityLivingBase e) {
        return GasAttach.state(e);
    }

    /** Once a level tick. */
    public static void tick(WorldServer level) {
        GasServerBase.tick(level);
    }

    /** The stand: {@link GasServerBase#standStep}. */
    public static void standStep(WorldServer level, EntityLivingBase e, GasKind gas, float conc) {
        GasServerBase.standStep(level, EntityBody.of(e), gas, conc);
    }

    /** Whether natural healing is shut for this one (the mustard's dose is at its first level). */
    public static boolean noRegen(EntityLivingBase e) {
        return GasServerBase.noRegen(EntityBody.of(e));
    }

    /** Vanilla milk drunk: the phosgene dose by half. */
    public static void milk(EntityLivingBase e) {
        GasServerBase.milk(EntityBody.of(e));
    }

    /** The acid's corrosion on this one, 0 to 0.75 (0 on a client: the armour is worked out on the server). */
    public static float corrosion(EntityLivingBase e) {
        return GasServerBase.corrosion(EntityBody.of(e));
    }

    /** NTM's hazard class of a gas's protection. */
    static ArmorRegistry.HazardClass hazard(GasProtection p) {
        return p == GasProtection.GAS_LUNG ? ArmorRegistry.HazardClass.GAS_LUNG : ArmorRegistry.HazardClass.GAS_BLISTERING;
    }

    /** The share of the mask's filter left; 1 for a helmet that has none to wear. */
    public static float filterLeft(@Nullable ItemStack head) {
        if (head == null || !(head.getItem() instanceof IGasMask)) return 1F;
        ItemStack filter = ArmorUtil.getGasMaskFilter(head);
        if (filter == null) return 1F;
        int max = filter.getMaxDamage();
        return max <= 0 ? 1F : (float) (max - filter.getItemDamage()) / max;
    }

    /** The armour slots that leave the skin bare to acid (head, chest, legs, feet). */
    public static int bareSlots(EntityLivingBase e) {
        boolean[] present = new boolean[4], power = new boolean[4];
        for (int i = 0; i < 4; i++) {
            ItemStack a = e.getEquipmentInSlot(HEAD - i);
            present[i] = a != null;
            // a piece of a set NTM keeps resistances for (26.2: getSetResistanceContaining)
            power[i] = present[i] && DamageResistanceHandler.itemInfoSet.containsKey(a.getItem());
        }
        return GasModel.bareSlots(present, power);
    }

    private static EntityLivingBase living(Body b) {
        return (EntityLivingBase) EntityBody.entity(b);
    }

    /** The living for {@link GasServerBase} (Wiring): each method the game call the gases' tick made in its place. */
    public static final class Reads implements GasBodies {
        @Override
        public void near(Object level, double x0, double y0, double z0, double x1, double y1, double z1, List<Body> out) {
            List<?> found = ((World) level).getEntitiesWithinAABB(EntityLivingBase.class, AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1));
            for (Object o : found) if (o instanceof EntityLivingBase e && e.isEntityAlive()) out.add(EntityBody.of(e));
        }

        @Override public int spared(Object level, SmokeCloud cloud) {
            return ChemClouds.spares((WorldServer) level, (SmokeClouds.Cloud) cloud);
        }

        @Override public long floorKey(Body b) {
            EntityLivingBase e = living(b);
            return GasFloor.key(MathHelper.floor_double(e.posX), MathHelper.floor_double(e.posY), MathHelper.floor_double(e.posZ));
        }

        // 26.2's isInWaterOrRain: 1.7.10's isWet, in water or rained on at its feet or head
        @Override public boolean wetOrRain(Body b) { return living(b).isWet(); }

        @Override public GasState state(Body b) { return GasAttach.state(living(b)); }
        @Override public @Nullable GasState existing(Body b) { return GasAttach.existing(living(b)); }

        @Override
        public void drop(Body b) {
            EntityLivingBase e = living(b);
            unslow(b);
            GasAttach.drop(e);
        }

        @Override public Object head(Body b) { return living(b).getEquipmentInSlot(HEAD); }
        @Override public boolean empty(Object stack) { return stack == null; }
        @Override public boolean protects(Body b, GasProtection p) { return ArmorRegistry.hasProtection(living(b), 3, hazard(p)); }
        @Override public boolean hazmat(Body b) { return ArmorUtil.checkForHazmat(living(b)); }
        @Override public float filterLeft(Object stack) { return GasServer.filterLeft((ItemStack) stack); }
        @Override public int bareSlots(Body b) { return GasServer.bareSlots(living(b)); }
        @Override public void wearFilter(Body b, int n) { ArmorUtil.damageGasMaskFilter(living(b), n); }

        @Override
        public void slow(Body b, float by) {
            IAttributeInstance speed = living(b).getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            if (speed == null) return;
            AttributeModifier old = speed.getModifier(SLOW_ID);
            if (old != null) {
                if (old.getAmount() == -by) return;
                speed.removeModifier(old);
            }
            // 26.2's ADD_MULTIPLIED_TOTAL is 1.7.10's operation 2; not saved (26.2: transient)
            speed.applyModifier(new AttributeModifier(SLOW_ID, "ntmgunfeel gas", -by, 2).setSaved(false));
        }

        @Override
        public void unslow(Body b) {
            IAttributeInstance speed = living(b).getEntityAttribute(SharedMonsterAttributes.movementSpeed);
            AttributeModifier old = speed == null ? null : speed.getModifier(SLOW_ID);
            if (old != null) speed.removeModifier(old);
        }

        @Override public void stopSprint(Body b) { living(b).setSprinting(false); }

        // 1.7.10 has no darkness: only the nausea is given, the darkness is left out (not-ported.txt)
        @Override
        public void refresh(Body b, int effect) {
            if (effect != NAUSEA) return;
            EntityLivingBase e = living(b);
            PotionEffect now = e.getActivePotionEffect(Potion.confusion);
            if (now == null || now.getDuration() < 60) e.addPotionEffect(new PotionEffect(Potion.confusion.id, 100, 0, true));
        }

        @Override public void blackLung(Body b, int n) { HbmLivingProps.incrementBlackLung(living(b), n); }
        @Override public boolean serverPlayer(Body b) { return EntityBody.entity(b) instanceof EntityPlayerMP; }

        @Override
        public void cough(Object level, Body b) {
            EntityPlayerMP p = (EntityPlayerMP) EntityBody.entity(b);
            World l = (World) level;
            GasPayloads.Cough.KIND.to(p, new GasPayloads.Cough(GasRules.COUGH_TICKS, ReaimTimes.flag(GasRules.COUGH_AIM_KEY, true)));
            l.playSoundEffect(p.posX, p.posY, p.posZ, "game.player.hurt", 0.4F, 0.6F + l.rand.nextFloat() * 0.2F);
        }

        // 1.7.10 has no line over the hotbar for a message: the chat
        @Override public void smell(Body b) {
            ((EntityPlayerMP) EntityBody.entity(b)).addChatComponentMessage(new ChatComponentTranslation("gas.ntmgunfeel.phosgene_smell"));
        }

        @Override
        public void hurt(Object level, Body b, float hp) {
            EntityLivingBase e = living(b);
            DamageSource type = ModDamageSource.cloud != null ? ModDamageSource.cloud : DamageSource.magic;
            int cooldown = e.hurtResistantTime;
            e.hurtResistantTime = 0;
            try {
                e.attackEntityFrom(type, hp);
            } finally {
                e.hurtResistantTime = cooldown;
            }
        }

        @Override
        public void send(Body b, float[] dose, float k, boolean noSprint) {
            GasPayloads.State.KIND.to((EntityPlayerMP) EntityBody.entity(b), new GasPayloads.State(dose, k, noSprint));
        }
    }
}
