package acup.gunfeel.ai.client;

import java.util.ArrayDeque;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import com.hbm.entity.mob.EntityDummy;
import com.hbm.entity.mob.EntityFBI;

import acup.gunfeel.ProneRender;
import acup.gunfeel.ai.AiPose;
import acup.gunfeel.compat.Feature;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

/**
 * An AI mob's animation on 1.7.10 (26.2: BotAnimation, MixinBotExtract, MixinBotPose). With no render state the bot's
 * frame is worked out as its draw starts and held through it (MixinBotRender): its body and head yaw and its walk go
 * into the draw's own numbers, its pose onto the model's parts each time the model is set up (MixinBotPose: the body,
 * the armour's two models, the hurt overlay's second draw, all the same pose), its item to the end of its forearm
 * (MixinBotHand). The FBI agent and the test dummy are the mobs the AI drives, known by their class.
 */
public final class BotRender {
    private BotRender() {}

    /** one bot's draw: the mob, its frame, the pose last worked out for it */
    static final class Draw {
        final EntityLivingBase e;
        final BotAnimator.Frame f;
        final float partial;
        @Nullable BotPoseCache pose;

        Draw(EntityLivingBase e, BotAnimator.Frame f, float partial) {
            this.e = e;
            this.f = f;
            this.partial = partial;
        }
    }

    /** Stands only: no breathing and no walk of the game's, so two poses can be measured against each other. */
    public static volatile boolean still;

    // the draws under way, the innermost last (a draw may hold another: a rider, a mob in a mob's render code)
    private static final ArrayDeque<Object> DRAWS = new ArrayDeque<>();
    private static final Object NONE = new Object();

    public static boolean animated(Entity e) {
        return e instanceof EntityFBI || e instanceof EntityDummy;
    }

    /** NTM's renderers of the two (their models are split when made, MixinBotModel) */
    public static boolean botRenderer(Object renderer) {
        // by name: vanilla's renderers are made too, maybe before NTM's classes can be looked at
        String n = renderer.getClass().getName();
        return n.equals("com.hbm.render.entity.mob.RenderFBI") || n.equals("com.hbm.render.entity.mob.RenderDummy");
    }

    /** RendererLivingEntity.doRender's start: a bot's frame, held until its end */
    public static void begin(EntityLivingBase e, float partial) {
        if (!Feature.MOB_AI.on() || !animated(e)) {
            DRAWS.push(NONE);
            return;
        }
        AiPose pose = AiPose.of(e);
        BotAnimator.Frame f = BotAnimator.frame(e, pose, e.worldObj.getTotalWorldTime(), partial, false);
        DRAWS.push(new Draw(e, f, partial));
    }

    /** doRender's end, by any of its returns */
    public static void end() {
        if (!DRAWS.isEmpty()) DRAWS.pop();
    }

    /** the bot being drawn, if the draw under way is the given mob's */
    static @Nullable Draw now(@Nullable Entity e) {
        Object d = DRAWS.peek();
        return d instanceof Draw b && b.e == e ? b : null;
    }

    /** the body's yaw this draw: the animator's (springs, the head first), or the game's */
    public static float bodyYaw(EntityLivingBase e, float game) {
        Draw d = now(e);
        return d == null || Float.isNaN(d.f.bodyYaw()) ? game : d.f.bodyYaw();
    }

    /** the head's yaw this draw */
    public static float headYaw(EntityLivingBase e, float game) {
        Draw d = now(e);
        return d == null || Float.isNaN(d.f.bodyYaw()) ? game : d.f.headYaw();
    }

    /** the walk's swing for vanilla's pose too (its kicks as it is hit): the animator's */
    public static float walk(Entity e, float game) {
        Draw d = now(e);
        return d == null || still ? game : d.f.walk();
    }

    public static float walkPos(Entity e, float game) {
        Draw d = now(e);
        return d == null || still ? game : d.f.walkPos();
    }

    /** falling dead a bot plays its own fall: not vanilla's tip onto its side as well */
    public static int deathTime(EntityLivingBase e, int game) {
        Draw d = now(e);
        return d != null && d.f.deathSec() >= 0F && BotClips.get(BotClips.DEATH) != null ? 0 : game;
    }

    /** setRotationAngles' start: a split model back at rest (1.7.10 keeps the last pose on its parts); a bot never aims a bow */
    public static void setUp(ModelBiped m, Entity e) {
        BotPoseCache.Model parts = m instanceof BotPoseModel h ? h.gunfeel$botParts() : null;
        if (parts == null) return;
        BotPoser.Parts p = parts.parts();
        rest(p.head(), p.bones().head());
        rest(p.body(), p.bones().body());
        rest(p.rightArm(), p.bones().rightArm());
        rest(p.leftArm(), p.bones().leftArm());
        rest(p.rightLeg(), p.bones().rightLeg());
        rest(p.leftLeg(), p.bones().leftLeg());
        BotPoser.rest(p);
        // NTM's RenderFBI sets the bow's aim on its models for every draw
        if (now(e) != null) m.aimedBow = false;
    }

    private static void rest(ModelRenderer part, @Nullable BotBones bone) {
        if (bone == null) return;
        part.setRotationPoint(bone.x0, bone.y0, bone.z0);
        part.rotateAngleX = part.rotateAngleY = part.rotateAngleZ = 0F;
    }

    /**
     * setRotationAngles' end: the crawl of a lying body (ProneRender), then a bot's pose on top. A bot lying with a gun
     * has its arms and legs from the poser, and keeps of vanilla's swim only the head tipped forward (26.2:
     * BotAnimation.noSwim and swimBack).
     */
    public static void pose(ModelBiped m, float limbSwing, float headPitch, Entity e) {
        Draw d = now(e);
        BotPoseCache.Model parts = m instanceof BotPoseModel h ? h.gunfeel$botParts() : null;
        if (d == null || parts == null) {
            ProneRender.crawl(m, limbSwing, headPitch, e);
            return;
        }
        float swim = e instanceof ProneRender.Swim s ? s.gunfeel$swim(d.partial) : 0F;
        if (swim > 0F && d.f.arm(AiPose.NO_GUN) < 0.5F) ProneRender.headOnly(m, e);
        else ProneRender.crawl(m, limbSwing, headPitch, e);
        d.pose = BotPoseCache.pose(d.pose, parts, d.f, swim, still ? 1F : d.f.walk(), still ? 0F : d.f.walkPos());
        m.bipedHeadwear.rotateAngleX = m.bipedHead.rotateAngleX;
        m.bipedHeadwear.rotateAngleY = m.bipedHead.rotateAngleY;
        m.bipedHeadwear.rotateAngleZ = m.bipedHead.rotateAngleZ;
        m.bipedHeadwear.setRotationPoint(m.bipedHead.rotationPointX, m.bipedHead.rotationPointY, m.bipedHead.rotationPointZ);
    }

    /**
     * RenderBiped.renderEquippedItems, after the right arm's postRender: the item goes to the end of the forearm, turned
     * with it about the elbow; through a throw recorded from a person the rifle goes with the left hand.
     */
    public static void hand(ModelBiped m, Entity e) {
        Draw d = now(e);
        ModelRenderer lower = d == null ? null : BotModel.lower(m.bipedRightArm);
        if (lower == null) return;
        BotPoseCache.Model parts = m instanceof BotPoseModel h ? h.gunfeel$botParts() : null;
        BotPoserCore.Carry carry = d.pose != null ? d.pose.carry() : null;
        if (carry != null && carry.w() > 0F && parts != null) {
            ModelRenderer upper = m.bipedRightArm;
            org.joml.Matrix4f to = new org.joml.Matrix4f().translation(upper.rotationPointX, upper.rotationPointY, upper.rotationPointZ)
                    .rotateZYX(upper.rotateAngleZ, upper.rotateAngleY, upper.rotateAngleX).invert()
                    .mul(BotPoser.carried(parts.parts(), carry, new org.joml.Matrix4f()));
            to.setTranslation(to.m30() / 16F, to.m31() / 16F, to.m32() / 16F);
            java.nio.FloatBuffer b = org.lwjgl.BufferUtils.createFloatBuffer(16);
            to.get(b);
            GL11.glMultMatrix(b);
            return;
        }
        lower.postRender(0.0625F);
        GL11.glTranslatef(-lower.rotationPointX / 16F, -lower.rotationPointY / 16F, -lower.rotationPointZ / 16F);
    }
}
