package acup.gunfeel;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MathHelper;

/**
 * A lying body drawn as 26.2 draws a crawling one (26.2: AvatarRenderer.setupRotations for players, MixinAiProneRender for
 * mobs; HumanoidModel.setupAnim for the arms and legs): the body tips forward by the swim amount, eased by .09 a tick
 * each way (Swim, MixinProneSwim), and is moved down and forward while it lies; the model's arms and legs crawl.
 * 1.7.10 draws players and mobs by the same RendererLivingEntity.rotateCorpse (MixinAiProneRender) and ModelBiped
 * (MixinProneModel), so one place serves both. Players only: a lying one is not drawn sneaking (MixinProneSneak).
 * <p>
 * The crawl is only for the body being drawn lying now: the first-person arm, drawn by the same model without
 * rotateCorpse, keeps its own pose.
 */
public final class ProneRender {
    private ProneRender() {}

    /** how far a body goes into the lying pose a tick, and back (26.2: Entity.updateSwimAmount) */
    public static final float STEP = 0.09F;

    /** an entity's eased swim amount (0 standing, 1 lying), on the client */
    public interface Swim {
        float gunfeel$swim(float partial);
    }

    /** the swim amount one tick on from was, for a body that lies or not */
    public static float next(float was, boolean lying) {
        return lying ? Math.min(1F, was + STEP) : Math.max(0F, was - STEP);
    }

    // the body laid down in this draw (null: none), its swim amount, and whether it lies (26.2: isVisuallySwimming)
    private static EntityLivingBase now;
    private static float swimNow;
    private static boolean lyingNow;

    /** rotateCorpse's end: a body with a swim amount tips forward, a lying one is moved down and forward */
    public static void layDown(EntityLivingBase e, float partial) {
        if (!(e instanceof Swim s)) return;
        float swim = s.gunfeel$swim(partial);
        if (swim <= 0F) return;
        boolean lying = Prone.lying(e);
        float lie = e.isInWater() ? -90F - (e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * partial) : -90F;
        GL11.glRotatef(swim * lie, 1F, 0F, 0F);
        if (lying) GL11.glTranslatef(0F, -1F, 0.3F);
        now = e;
        swimNow = swim;
        lyingNow = lying;
    }

    /** the body's draw is over */
    public static void drawn(EntityLivingBase e) {
        if (now == e) now = null;
    }

    /** a body laid down now and lying: not drawn sneaking */
    public static boolean lying(EntityLivingBase e) {
        return Prone.lying(e);
    }

    /** setRotationAngles' end: the crawl of 26.2's HumanoidModel, for the body laid down now */
    public static void crawl(ModelBiped m, float limbSwing, float headPitch, Entity e) {
        if (e == null || e != now) return;
        float swim = swimNow;
        m.bipedHead.rotateAngleX = rotlerp(swim, m.bipedHead.rotateAngleX, lyingNow ? (float) (-Math.PI / 4) : headPitch * (float) (Math.PI / 180));
        m.bipedHeadwear.rotateAngleX = m.bipedHead.rotateAngleX;
        m.bipedHeadwear.rotateAngleY = m.bipedHead.rotateAngleY;

        // 1.7.10 swings the right arm only
        float r = m.onGround > 0F ? 0F : swim, l = swim;
        if (!(e instanceof EntityPlayer p && p.isUsingItem())) {
            float f = limbSwing % 26F;
            if (f < 14F) {
                float q = 1.8707964F * quadratic(f) / quadratic(14F);
                arm(m.bipedLeftArm, l, true, 0F, (float) Math.PI, (float) Math.PI + q);
                arm(m.bipedRightArm, r, false, 0F, (float) Math.PI, (float) Math.PI - q);
            } else if (f < 22F) {
                float t = (f - 14F) / 8F;
                arm(m.bipedLeftArm, l, true, (float) (Math.PI / 2) * t, (float) Math.PI, 5.012389F - 1.8707964F * t);
                arm(m.bipedRightArm, r, false, (float) (Math.PI / 2) * t, (float) Math.PI, 1.2707963F + 1.8707964F * t);
            } else {
                float t = (f - 22F) / 4F;
                arm(m.bipedLeftArm, l, true, (float) (Math.PI / 2) - (float) (Math.PI / 2) * t, (float) Math.PI, (float) Math.PI);
                arm(m.bipedRightArm, r, false, (float) (Math.PI / 2) - (float) (Math.PI / 2) * t, (float) Math.PI, (float) Math.PI);
            }
        }
        m.bipedLeftLeg.rotateAngleX = lerp(swim, m.bipedLeftLeg.rotateAngleX, 0.3F * MathHelper.cos(limbSwing * 0.33333334F + (float) Math.PI));
        m.bipedRightLeg.rotateAngleX = lerp(swim, m.bipedRightLeg.rotateAngleX, 0.3F * MathHelper.cos(limbSwing * 0.33333334F));
    }

    /** a bot lying with a gun: of the crawl only the head tipped forward, its arms and legs the poser's */
    public static void headOnly(ModelBiped m, Entity e) {
        if (e == null || e != now) return;
        m.bipedHead.rotateAngleX = rotlerp(swimNow, m.bipedHead.rotateAngleX, (float) (-Math.PI / 4));
        m.bipedHeadwear.rotateAngleX = m.bipedHead.rotateAngleX;
    }

    // 26.2 turns the left arm the short way round (rotlerpRad), the right one straight (lerp)
    private static void arm(net.minecraft.client.model.ModelRenderer a, float k, boolean shortWay, float x, float y, float z) {
        if (shortWay) {
            a.rotateAngleX = rotlerp(k, a.rotateAngleX, x);
            a.rotateAngleY = rotlerp(k, a.rotateAngleY, y);
            a.rotateAngleZ = rotlerp(k, a.rotateAngleZ, z);
        } else {
            a.rotateAngleX = lerp(k, a.rotateAngleX, x);
            a.rotateAngleY = lerp(k, a.rotateAngleY, y);
            a.rotateAngleZ = lerp(k, a.rotateAngleZ, z);
        }
    }

    static float lerp(float k, float from, float to) {
        return from + k * (to - from);
    }

    /** from, turned k of the short way to to (26.2: HumanoidModel.rotlerpRad) */
    static float rotlerp(float k, float from, float to) {
        float d = (to - from) % (float) (Math.PI * 2);
        if (d < (float) -Math.PI) d += (float) (Math.PI * 2);
        if (d >= (float) Math.PI) d -= (float) (Math.PI * 2);
        return from + k * d;
    }

    private static float quadratic(float x) {
        return -65F * x + x * x;
    }
}
