package acup.gunfeel;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityThrowableNT;

import acup.gunfeel.ai.Stance;
import acup.gunfeel.host.Body;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IEntityOwnable;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

/**
 * 1.7.10's Body for core: each call the entity's own getter now (no copy). What 1.7.10 has not:
 * <ul>
 * <li>The place is the feet's, as on 26.2, on both sides: 1.7.10's posY is yOffset above them (the client's own
 * player's at its eyes).</li>
 * <li>No poses: the stance is kept here ({@link #stance(byte)}, set by the mod's prone and by the AI), and a player
 * sneaking crouches. Crouching changes a player's eyes only, as the game does; its box stays 1.8.</li>
 * <li>No off hand, no elytra, no spectators, no left-handed mobs: an empty hand, false.</li>
 * <li>No entity tags: the mod's own, in the entity's Forge data ({@link #tag}).</li>
 * </ul>
 */
public final class EntityBody implements Body {
    /** a standing player's eyes (the game's yOffset on the client), and how much lower a sneaking one's are */
    private static final float PLAYER_EYE = 1.62F, SNEAK = 0.08F;
    private static final String TAGS = "ntmgunfeel.tags";

    private final Entity e;
    private volatile byte stance = Stance.STAND;
    // a player made to lie, and one lying by that until there is room to stand (Stances)
    boolean forced, getsUp;
    // its size and eyes standing, noted when it leaves that stance
    private float standWidth, standHeight, standEye;
    // a player's step over the last server tick (PlayerSteps)
    private double stepX, stepY, stepZ, lastX, lastY, lastZ;
    private boolean stepped;
    private @Nullable GameRandom random;

    /** the one for the entity: {@link #of}, kept on it (MixinEntityBody) */
    public EntityBody(Entity e) {
        this.e = e;
    }

    /** the entity's one Body */
    public static Body of(Entity e) {
        return ((BodyOwner) e).gunfeel$body();
    }

    /** the entity behind it */
    public Entity entity() {
        return e;
    }

    /** the entity behind a Body, or null for none */
    public static @Nullable Entity entity(@Nullable Body b) {
        return b == null ? null : ((EntityBody) b).e;
    }

    /** the type's number (EntityTypeNumbers), also outside this package */
    public static int typeNumber(Entity e) {
        return EntityTypeNumbers.number(e);
    }

    // ---- the mod's own state of it

    /** It takes this stance ({@link Stance}); its box is the caller's to change, after this. */
    public void stance(byte s) {
        if (stance == Stance.STAND && s != Stance.STAND) {
            standEye = eyeHeight();
            standWidth = e.width;
            standHeight = e.height;
        }
        stance = s;
    }

    /** the stance it was given, without the game's own crouching and sleeping */
    byte kept() {
        return stance;
    }

    /** The mod's tag on it, kept with it in the save (26.2: /tag). */
    public void tag(String tag, boolean on) {
        var tags = e.getEntityData().getCompoundTag(TAGS);
        if (on) tags.setBoolean(tag, true);
        else tags.removeTag(tag);
        e.getEntityData().setTag(TAGS, tags);
    }

    /** A server tick is over: a player's step since the last one (its own prevPos moves with each of its packets). */
    void step() {
        double y = y();
        if (stepped) {
            stepX = e.posX - lastX;
            stepY = y - lastY;
            stepZ = e.posZ - lastZ;
        }
        stepped = true;
        lastX = e.posX;
        lastY = y;
        lastZ = e.posZ;
    }

    // ---- Body

    @Override public int id() { return e.getEntityId(); }
    @Override public int typeNumber() { return EntityTypeNumbers.number(e); }
    @Override public int age() { return e.ticksExisted; }
    @Override public boolean living() { return e instanceof EntityLivingBase; }
    @Override public boolean player() { return e instanceof EntityPlayer; }
    @Override public @Nullable String profileName() { return e instanceof EntityPlayer p ? p.getGameProfile().getName() : null; }
    @Override public double x() { return e.posX; }
    // Entity.setPosition puts the box's bottom there
    @Override public double y() { return e.posY - e.yOffset + e.ySize; }
    @Override public double z() { return e.posZ; }
    @Override public int blockX() { return MathHelper.floor_double(e.posX); }
    @Override public int blockY() { return MathHelper.floor_double(y()); }
    @Override public int blockZ() { return MathHelper.floor_double(e.posZ); }
    @Override public float bbHeight() { return e.height; }

    @Override
    public float eyeHeight() {
        if (stance == Stance.PRONE) return Stance.PRONE_EYE;
        if (e instanceof EntityPlayer p) {
            if (p.isPlayerSleeping()) return 0.2F;
            // getEyeHeight is over posY, which each side keeps elsewhere: what a mod added to it is told by its default
            return PLAYER_EYE + (p.getEyeHeight() - p.getDefaultEyeHeight()) - (p.isSneaking() ? SNEAK : 0F);
        }
        return stance == Stance.CROUCH ? Stance.CROUCH_EYE : e.getEyeHeight();
    }

    @Override
    public float eyeHeight(byte s) {
        switch (s) {
            case Stance.STAND: return e instanceof EntityPlayer ? PLAYER_EYE : stance == Stance.STAND ? e.getEyeHeight() : standEye;
            case Stance.CROUCH: return e instanceof EntityPlayer ? PLAYER_EYE - SNEAK : Stance.CROUCH_EYE;
            case Stance.PRONE: return Stance.PRONE_EYE;
            default: throw new IllegalArgumentException("stance " + s);
        }
    }

    @Override
    public float height(byte s) {
        switch (s) {
            case Stance.STAND: return standing(e.height, standHeight);
            case Stance.CROUCH: return e instanceof EntityPlayer ? standing(e.height, standHeight) : Stance.CROUCH_HEIGHT;
            case Stance.PRONE: return Stance.PRONE_HEIGHT;
            default: throw new IllegalArgumentException("stance " + s);
        }
    }

    private float standing(float now, float noted) {
        return stance == Stance.STAND ? now : noted;
    }

    @Override
    public void eye(double[] out) {
        out[0] = e.posX;
        out[1] = y() + eyeHeight();
        out[2] = e.posZ;
    }

    @Override public void look(double[] out) { look(e.rotationPitch, e.rotationYaw, out); }

    @Override
    public void view(float partial, double[] out) {
        float yaw = yHeadRot(), from = e instanceof EntityLivingBase l ? l.prevRotationYawHead : e.prevRotationYaw;
        if (partial == 1F) look(e.rotationPitch, yaw, out);
        else look(e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * partial, from + (yaw - from) * partial, out);
    }

    private static void look(float pitch, float yaw, double[] out) {
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw), flat = Math.cos(p);
        out[0] = -Math.sin(y) * flat;
        out[1] = -Math.sin(p);
        out[2] = Math.cos(y) * flat;
    }

    @Override
    public void motion(double[] out) {
        out[0] = e.motionX;
        out[1] = e.motionY;
        out[2] = e.motionZ;
    }

    @Override
    public void lastSpeed(double[] out) {
        boolean counted = e instanceof EntityPlayer && !e.worldObj.isRemote;
        out[0] = counted ? stepX : e.posX - e.prevPosX;
        out[1] = counted ? stepY : e.posY - e.prevPosY;
        out[2] = counted ? stepZ : e.posZ - e.prevPosZ;
    }

    @Override
    public void knownSpeed(double[] out) {
        if (!(e instanceof EntityPlayer) && e.riddenByEntity instanceof EntityPlayer p && e.isEntityAlive()) of(p).lastSpeed(out);
        else lastSpeed(out);
    }

    @Override
    public void box(double[] out) {
        AxisAlignedBB b = e.boundingBox;
        out[0] = b.minX;
        out[1] = b.minY;
        out[2] = b.minZ;
        out[3] = b.maxX;
        out[4] = b.maxY;
        out[5] = b.maxZ;
    }

    @Override public float yRot() { return e.rotationYaw; }
    @Override public float yHeadRot() { return e instanceof EntityLivingBase l ? l.rotationYawHead : 0F; }
    @Override public float yBodyRot() { return ((EntityLivingBase) e).renderYawOffset; }
    @Override public float xRot() { return e.rotationPitch; }
    @Override public boolean onGround() { return e.onGround; }
    @Override public boolean inWater() { return e.isInWater(); }
    @Override public boolean eyeInWater() { return e.isInsideOfMaterial(Material.water); }
    @Override public boolean passenger() { return e.ridingEntity != null; }

    @Override
    public GameRandom random() {
        GameRandom r = random;
        // Entity.rand is not for everyone to see: a living one's has a getter, another's numbers are its level's
        if (r == null) random = r = GameRandoms.of(e instanceof EntityLivingBase l ? l.getRNG() : e.worldObj.rand);
        return r;
    }

    @Override public boolean climbing() { return ((EntityLivingBase) e).isOnLadder(); }
    @Override public boolean crouching() { return stance() == Stance.CROUCH; }

    @Override
    public String poseName() {
        byte s = stance();
        return s == Stance.STAND ? "STANDING" : s == Stance.CROUCH ? "CROUCHING" : s == Stance.PRONE ? "SWIMMING" : "SLEEPING";
    }

    @Override public boolean sprinting() { return e.isSprinting(); }
    @Override public boolean lying() { return stance == Stance.PRONE; }
    @Override public boolean crawling() { return stance == Stance.PRONE && !e.isInWater(); }
    @Override public boolean fallFlying() { return false; }
    @Override public boolean flying() { return e instanceof EntityPlayer p && p.capabilities.isFlying; }
    @Override public boolean sleeping() { return ((EntityLivingBase) e).isPlayerSleeping(); }

    @Override
    public byte stance() {
        if (stance != Stance.STAND) return stance;
        if (!(e instanceof EntityPlayer p)) return Stance.STAND;
        return p.isPlayerSleeping() ? (byte) -1 : p.isSneaking() ? Stance.CROUCH : Stance.STAND;
    }

    @Override
    public void typeBox(double[] out) {
        double half = standing(e.width, standWidth) / 2.0, y = y();
        out[0] = e.posX - half;
        out[1] = y;
        out[2] = e.posZ - half;
        out[3] = e.posX + half;
        out[4] = y + standing(e.height, standHeight);
        out[5] = e.posZ + half;
    }

    @Override public boolean alive() { return e.isEntityAlive(); }
    @Override public boolean removed() { return e.isDead; }

    @Override
    public @Nullable Body owner() {
        Entity o = e instanceof EntityThrowableNT t ? t.getThrower() : e instanceof EntityThrowable t ? t.getThrower()
                : e instanceof EntityArrow a ? a.shootingEntity : e instanceof EntityFireball f ? f.shootingEntity : null;
        return o == null ? null : of(o);
    }

    @Override public float health() { return ((EntityLivingBase) e).getHealth(); }
    @Override public @Nullable Body lastHurtBy() { return orNull(((EntityLivingBase) e).getAITarget()); }
    @Override public int lastHurtTime() { return ((EntityLivingBase) e).func_142015_aE(); }
    @Override public @Nullable Body killCredit() { return orNull(((EntityLivingBase) e).func_94060_bK()); }

    private static @Nullable Body orNull(@Nullable Entity e) {
        return e == null ? null : of(e);
    }

    @Override public float maxHealth() { return ((EntityLivingBase) e).getMaxHealth(); }
    @Override public boolean spectator() { return false; }
    @Override public boolean creative() { return e instanceof EntityPlayer p && p.capabilities.isCreativeMode; }
    @Override public boolean leftHanded() { return false; }
    @Override public int held(int hand) { return hand == MAIN_HAND ? ItemNumbers.number(((EntityLivingBase) e).getHeldItem()) : 0; }
    // 1.7.10's slots: 0 the hand, 1 the feet .. 4 the head
    @Override public int worn(int slot) { return ItemNumbers.number(((EntityLivingBase) e).getEquipmentInSlot(4 - slot)); }
    @Override public double speed() { return ((EntityLivingBase) e).getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue(); }

    @Override
    public int effectAmplifier(int which) {
        Potion p;
        switch (which) {
            case EFFECT_REGENERATION: p = Potion.regeneration; break;
            case EFFECT_RESISTANCE: p = Potion.resistance; break;
            default: throw new IllegalArgumentException("no effect " + which);
        }
        PotionEffect has = ((EntityLivingBase) e).getActivePotionEffect(p);
        return has == null ? -1 : has.getAmplifier();
    }

    @Override public UUID uuid() { return e.getUniqueID(); }

    @Override
    public @Nullable String team() {
        Team t = e instanceof EntityLivingBase l ? l.getTeam() : null;
        return t == null ? null : t.getRegisteredName();
    }

    @Override public boolean tagged(String tag) { return e.getEntityData().getCompoundTag(TAGS).getBoolean(tag); }
    @Override public boolean villager() { return e instanceof EntityVillager; }

    @Override
    public boolean ownerReferenced() {
        String id = e instanceof IEntityOwnable o ? o.func_152113_b() : e instanceof EntityHorse h ? h.func_152119_ch() : null;
        return id != null && !id.isEmpty();
    }

    @Override public boolean customNamed() { return e instanceof EntityLiving l && l.hasCustomNameTag(); }
    @Override public Object level() { return e.worldObj; }
}
