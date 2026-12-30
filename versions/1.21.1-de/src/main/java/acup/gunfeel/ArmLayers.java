// 1.21.1-de's own ArmLayers (echo): the shared one (src/main/java/acup/gunfeel/ArmLayers.java) runs 26.2's layers,
// which submit render-state models to a collector; 1.21.1's layers draw the entity straight into a MultiBufferSource.
// The same idea here: the player renderer's layers run with the arm posed as our arm box and every other part of the
// player model moved far away (an armour layer copies those poses to its own model), the vertices they write held per
// render type, kept near the arm and cut at its cut (core's ArmLayerClip), handed to the collector as custom geometry.
// A layer that draws whole models other than the parent's (a cape, a head item) is left out as on 26.2 (skipped). The
// public calls are the shared file's (Arms, GunFeel, the stand's takeNanos): a change of those goes to both files.
package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.gunfeel.mixin.mc.LivingEntityRendererAccess;
import acup.gunfeel.mixin.mc.PlayerRendererAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SpinAttackEffectLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;

public final class ArmLayers {
    // pixels the parts other than the drawn arm are moved by while the layers run
    private static final float AWAY = 16000F;

    private static PlayerRenderer renderer;
    private static boolean fresh, prepared, failed;
    // the frame's arguments of the layers' render (LivingEntityRenderer.render's): limb swing and amount, the partial
    // tick, age, head yaw and pitch
    private static final float[] ARGS = new float[6];
    // weak: a player left for the main menu does not keep its world
    private static java.lang.ref.WeakReference<LocalPlayer> owner = new java.lang.ref.WeakReference<>(null);
    private static final boolean[] SLEEVE = new boolean[2];

    private ArmLayers() {
    }

    // leaving a world: the player is let go (read again in the next world)
    public static void leave() {
        prepared = false;
        ArmLayerFails.leave();
        owner = new java.lang.ref.WeakReference<>(null);
    }

    // a new frame of the gun in hand: the player's model is read again on first use
    public static void newFrame() {
        fresh = true;
        ArmLayerFails.newFrame();
    }

    // whether the skin's second layer shows on this arm the way the third-person model has it now; null = armArmor
    // off or nothing read
    public static Boolean sleeve(boolean right) {
        return prepare() ? SLEEVE[right ? 0 : 1] : null;
    }

    private static boolean prepare() {
        if (!Config.armArmor || failed) return false;
        if (!fresh) return prepared && owner.get() == Minecraft.getInstance().player;
        fresh = false;
        prepared = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) return false;
        try {
            if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer r)) return false;
            float partial = ItemRenderWeaponBase.interp;
            // as LivingEntityRenderer.render works out its model's and layers' arguments (no vehicle, never upside down)
            float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
            float head = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
            float swing = 0F, amount = 0F;
            if (!player.isPassenger() && player.isAlive()) {
                amount = Math.min(player.walkAnimation.speed(partial), 1F);
                swing = player.walkAnimation.position(partial);
            }
            ARGS[0] = swing;
            ARGS[1] = amount;
            ARGS[2] = partial;
            ARGS[3] = player.tickCount + partial;
            ARGS[4] = head - body;
            ARGS[5] = Mth.lerp(partial, player.xRotO, player.getXRot());
            PlayerModel<AbstractClientPlayer> model = r.getModel();
            ((PlayerRendererAccess) r).gunfeel$setModelProperties(player);
            setup(model, player);
            SLEEVE[0] = model.rightSleeve.visible;
            SLEEVE[1] = model.leftSleeve.visible;
            renderer = r;
            owner = new java.lang.ref.WeakReference<>(player);
            prepared = true;
        } catch (Throwable t) {
            failed = true;
            GunFeel.LOGGER.warn("armArmor: could not read the player's model, armour on the arms is off", t);
        }
        return prepared;
    }

    private static void setup(PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer player) {
        model.prepareMobModel(player, ARGS[0], ARGS[1], ARGS[2]);
        model.setupAnim(player, ARGS[0], ARGS[1], ARGS[3], ARGS[4], ARGS[5]);
    }

    // the layers that never sit on an arm or must not be drawn there: the held item (the gun itself), arrows and
    // stingers stuck in the body, the cape, the head item, elytra, parrots, ears, the riptide swirl
    private static boolean skipped(RenderLayer<?, ?> layer) {
        return layer instanceof ItemInHandLayer || layer instanceof StuckInBodyLayer || layer instanceof CapeLayer
                || layer instanceof CustomHeadLayer || layer instanceof ElytraLayer || layer instanceof ParrotOnShoulderLayer
                || layer instanceof Deadmau5EarsLayer || layer instanceof SpinAttackEffectLayer || layer instanceof RowLayer.Layer;
    }

    // m: the arm box's pose (Arms.submit; the arm part, offset as PlayerModel's, drawn in it); shown: pixels of the
    // arm drawn from the hand end (12 = whole)
    public static void submit(SubmitNodeCollector collector, int light, Matrix4f m, boolean right, int shown) {
        long t0 = System.nanoTime();
        try {
            submitLayers(collector, light, m, right, shown);
        } finally {
            nanos += System.nanoTime() - t0;
        }
    }

    // the time spent here and in the drawing the layers left for later, since the last call (the stand's measure)
    static long nanos;

    static long takeNanos() {
        long n = nanos;
        nanos = 0L;
        return n;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void submitLayers(SubmitNodeCollector collector, int light, Matrix4f m, boolean right, int shown) {
        if (!prepare()) return;
        LocalPlayer player = owner.get();
        PlayerRenderer r = renderer;
        if (player == null || r == null) return;
        Matrix4f toArm = new Matrix4f(m).invert();
        if (!Float.isFinite(toArm.m00() + toArm.m11() + toArm.m22() + toArm.m30() + toArm.m31() + toArm.m32())) return;
        Cut cut = new Cut(toArm, shown < 12 ? (12 - shown) / 16F : Float.NaN, right);
        PlayerModel<AbstractClientPlayer> model = r.getModel();
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        // the parts an armour layer copies (HumanoidModel.copyPropertiesTo) and the skin's layers over them
        ModelPart[] others = { model.head, model.hat, model.body, right ? model.leftArm : model.rightArm, model.rightLeg,
                model.leftLeg, model.jacket, right ? model.leftSleeve : model.rightSleeve, model.rightPants, model.leftPants };
        boolean[] visible = new boolean[others.length];
        PartPose[] pose = new PartPose[others.length];
        PartPose armPose = null, sleevePose = null;
        boolean armShown = arm.visible;
        try {
            // as LivingEntityRenderer does before its layers
            setup(model, player);
            armPose = arm.storePose();
            sleevePose = sleeve.storePose();
            rest(arm, right);
            sleeve.copyFrom(arm);
            for (int i = 0; i < others.length; i++) {
                visible[i] = others[i].visible;
                pose[i] = others[i].storePose();
                others[i].visible = false;
                others[i].y += AWAY;
            }
            arm.visible = true;
            Object[] worn = worn(player);
            for (RenderLayer layer : ((LivingEntityRendererAccess) r).gunfeel$layers()) {
                if (skipped(layer)) continue;
                Buffers buffers = new Buffers();
                boolean drawn = layer(m, layer.getClass(), worn, stack -> layer.render(stack, buffers, light, player,
                        ARGS[0], ARGS[1], ARGS[2], ARGS[3], ARGS[4], ARGS[5]));
                if (drawn) buffers.submit(collector, cut);
            }
        } finally {
            for (int i = 0; i < others.length; i++) {
                if (pose[i] != null) others[i].loadPose(pose[i]);
                others[i].visible = visible[i];
            }
            if (armPose != null) arm.loadPose(armPose);
            if (sleevePose != null) sleeve.loadPose(sleevePose);
            arm.visible = armShown;
        }
    }

    // The arm as the mod's own arm box has it (Arms.submit): hanging at y 2 whatever the skin. The rest pose of 1.21.1's
    // slim model hangs at y 2.5, and its armour would sit half a pixel below the arm.
    static void rest(ModelPart arm, boolean right) {
        arm.resetPose();
        arm.x = right ? -5F : 5F;
        arm.y = 2F;
        arm.z = 0F;
    }

    static final int TRIES = ArmLayerFails.TRIES;

    // One layer on the arm at the arm's pose m, with a stack of its own (as the shared file). False: left out, or it threw.
    static boolean layer(Matrix4f m, Class<?> type, Object[] worn, java.util.function.Consumer<PoseStack> draw) {
        ArmLayerFails.settle();
        ArmLayerFails.Failed key = new ArmLayerFails.Failed(type, worn);
        ArmLayerFails.Fails fails = ArmLayerFails.get(key);
        if (ArmLayerFails.skipped(fails)) return false;
        PoseStack pose = new PoseStack();
        pose.mulPose(m);
        try {
            draw.accept(pose);
            return true;
        } catch (Throwable t) {
            int n = ArmLayerFails.failed(key, fails);
            if (ArmLayerFails.warn(type)) GunFeel.LOGGER.warn("armArmor: layer {} failed on the arm", type.getName(), t);
            if (n == TRIES) GunFeel.LOGGER.warn("armArmor: layer {} failed on the arm in {} frames in a row with this armour on, left out of the arms until the world is left",
                    type.getName(), TRIES);
            return false;
        }
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOUR = {net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET};

    private static Object[] worn(LocalPlayer player) {
        Object[] out = new Object[ARMOUR.length];
        if (player == null) return out;
        for (int i = 0; i < ARMOUR.length; i++) {
            net.minecraft.world.item.ItemStack stack = player.getItemBySlot(ARMOUR[i]);
            out[i] = stack.isEmpty() ? null : stack.getItem();
        }
        return out;
    }

    // What one layer writes, a Clip per render type it asks for (a type asked again goes on in the same Clip); lines
    // and the like are not kept (no triangles to cut)
    private static final class Buffers implements MultiBufferSource {
        private final List<RenderType> types = new ArrayList<>(2);
        private final List<Clip> clips = new ArrayList<>(2);
        // what is not kept is not held either
        private static final VertexConsumer NONE = new VertexConsumer() {
            @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
            @Override public VertexConsumer setUv(float u, float v) { return this; }
            @Override public VertexConsumer setUv1(int u, int v) { return this; }
            @Override public VertexConsumer setUv2(int u, int v) { return this; }
            @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        };

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            int i = types.indexOf(type);
            if (i >= 0) return clips.get(i);
            VertexFormat.Mode mode = type.mode();
            int n = mode == VertexFormat.Mode.QUADS ? 4 : mode == VertexFormat.Mode.TRIANGLES ? 3 : 0;
            if (n == 0) return NONE;
            Clip c = new Clip(n);
            types.add(type);
            clips.add(c);
            return c;
        }

        // the vertices are already where the layer put them (its stack began at the arm's pose): the geometry's own
        // pose is not used again
        void submit(SubmitNodeCollector collector, Cut cut) {
            for (int i = 0; i < types.size(); i++) {
                RenderType type = types.get(i);
                Clip clip = clips.get(i);
                collector.submitCustomGeometry(new PoseStack(), type, (p, buffer) -> cut.run(buffer, type, clip));
            }
        }
    }

    // Keeps the primitives near the arm and cuts them at the arm's cut (y in the arm's frame below `y` dropped).
    static final class Cut {
        final Matrix4f toArm;
        final float y;
        final boolean right;

        Cut(Matrix4f toArm, float y, boolean right) {
            this.toArm = toArm;
            this.y = y;
            this.right = right;
        }

        void run(VertexConsumer buffer, RenderType type, Clip clip) {
            if (failed) return;
            long t0 = System.nanoTime();
            try {
                clip.flush(buffer, this, type);
            } catch (Throwable t) {
                // run in the batch flush: a failure turns armArmor off instead of ending the game
                failed = true;
                GunFeel.LOGGER.warn("armArmor: drawing on the arm failed, armour on the arms is off", t);
            }
            nanos += System.nanoTime() - t0;
        }
    }

    // The vertices as they come (core's ArmLayerClip holds them), then sent on primitive by primitive: dropped far from
    // the arm, cut at its cut. It is its own Out too, to the layer's buffer
    static final class Clip extends ArmLayerClip implements VertexConsumer, ArmLayerClip.Out {
        Clip(int per) {
            super(per);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            inVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255);
        }

        @Override
        public VertexConsumer setColor(int argb) {
            inColor(argb);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            inUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            inOverlay(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            inLight(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            inNormal(x, y, z);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            inFull(x, y, z, color, u, v, overlay, light, nx, ny, nz);
        }

        // the layer's buffer, and the vertex begun last in it, while a flush sends on
        private VertexConsumer to, w;

        void flush(VertexConsumer to, Cut cut, RenderType type) {
            boolean log = TestLog.frames();
            this.to = to;
            flush(this, cut.toArm, cut.y, cut.right, log);
            if (log && out > 0) TestLog.c(-1, "arm_layer", "right", cut.right, "type", type.toString(), "cut", Float.isNaN(cut.y) ? 12 : 12 - Math.round(cut.y * 16F),
                    "in", in, "out", out, "min", out == 0 ? null : new org.joml.Vector3f(box[0], box[1], box[2]),
                    "max", out == 0 ? null : new org.joml.Vector3f(box[3], box[4], box[5]));
        }

        @Override
        public void full(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            to.addVertex(x, y, z, color, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void vertex(float x, float y, float z) {
            w = to.addVertex(x, y, z);
        }

        @Override
        public void color(int argb) {
            w.setColor(argb);
        }

        @Override
        public void uv(float u, float v) {
            w.setUv(u, v);
        }

        @Override
        public void overlay(int u, int v) {
            w.setUv1(u, v);
        }

        @Override
        public void light(int u, int v) {
            w.setUv2(u, v);
        }

        @Override
        public void normal(float x, float y, float z) {
            w.setNormal(x, y, z);
        }
    }
}
