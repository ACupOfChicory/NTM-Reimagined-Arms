package acup.gunfeel;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.gunfeel.mixin.mc.LivingEntityRendererAccess;
import acup.gunfeel.mixin.mc.ModelPartAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SpinAttackEffectLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

// armArmor: what the player model wears on its arms in third person, drawn on the arms holding a gun. The player
// renderer's own layers are run (vanilla armour with its dye, trims and glint, NTM's suits, other mods' layers), with
// the arm posed as our arm box: the same pose, thickness and cut. Whatever they submit is kept only where it sits on
// that arm: a model with an arm draws that arm alone; any other geometry is kept near the arm, the rest of the
// player model having been moved far away for the moment (NTM's female body layer draws head and body whatever is
// hidden). Where our arm is cut at the shoulder end, the layers are cut there too.
public final class ArmLayers {
    // pixels the parts other than the drawn arm are moved by while the layers run; geometry beyond KEEP (in the arm's
    // frame, blocks before its scale) is thrown away
    private static final float AWAY = 16000F;

    private static AvatarRenderer<AbstractClientPlayer> renderer;
    private static AvatarRenderState state;
    private static boolean fresh, prepared, failed;
    // weak: a player left for the main menu does not keep its world
    private static java.lang.ref.WeakReference<LocalPlayer> owner = new java.lang.ref.WeakReference<>(null);
    private static final boolean[] SLEEVE = new boolean[2];
    private static final Set<Class<?>> WARNED = new java.util.HashSet<>();
    // leave() runs on the network thread: it only asks, and the render thread lets the failures go (settle) before it
    // reads them again, so a count it was writing does not come back into the next world
    private static volatile boolean left;

    private ArmLayers() {
    }

    // leaving a world: the player and its render state are let go (read again in the next world)
    public static void leave() {
        prepared = false;
        left = true;
        state = null;
        owner = new java.lang.ref.WeakReference<>(null);
    }

    // a new frame of the gun in hand: the player's render state is read again on first use
    public static void newFrame() {
        fresh = true;
        frame++;
        settle();
    }

    private static void settle() {
        if (!left) return;
        left = false;
        FAILED.clear();
        WARNED.clear();
    }

    // whether the skin's second layer shows on this arm the way the third-person model has it now (NTM hides it under
    // its suits); null = armArmor off or nothing read
    public static Boolean sleeve(boolean right) {
        return prepare() ? SLEEVE[right ? 0 : 1] : null;
    }

    private static boolean prepare() {
        if (!Config.armArmor || failed) return false;
        // read in this frame for this player (a new world brings a new one)
        if (!fresh) return prepared && owner.get() == Minecraft.getInstance().player;
        fresh = false;
        prepared = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        try {
            AvatarRenderer<AbstractClientPlayer> r = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
            AvatarRenderState s = r.createRenderState(player, ItemRenderWeaponBase.interp);
            // the layers are drawn in the hand's frame: no outline (glowing), and none for a spectator (as AvatarRenderer)
            s.outlineColor = 0;
            if (s.isSpectator) return false;
            PlayerModel model = r.getModel();
            model.setupAnim(s);
            SLEEVE[0] = model.rightSleeve.visible;
            SLEEVE[1] = model.leftSleeve.visible;
            renderer = r;
            state = s;
            owner = new java.lang.ref.WeakReference<>(player);
            prepared = true;
        } catch (Throwable t) {
            failed = true;
            GunFeel.LOGGER.warn("armArmor: could not read the player's model, armour on the arms is off", t);
        }
        return prepared;
    }

    // the layers that never sit on an arm or must not be drawn there: the held item (the gun itself), arrows and
    // stingers stuck in the body, the cape, the head item, elytra, parrots, ears, the riptide swirl
    private static boolean skipped(RenderLayer<?, ?> layer) {
        return layer instanceof ItemInHandLayer || layer instanceof StuckInBodyLayer || layer instanceof CapeLayer
                || layer instanceof CustomHeadLayer || layer instanceof WingsLayer || layer instanceof ParrotOnShoulderLayer
                || layer instanceof Deadmau5EarsLayer || layer instanceof SpinAttackEffectLayer;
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
        // leave() may let the state go on the network thread while the layers draw: they keep this frame's
        AvatarRenderState state = ArmLayers.state;
        if (state == null) return;
        Matrix4f toArm = new Matrix4f(m).invert();
        if (!Float.isFinite(toArm.m00() + toArm.m11() + toArm.m22() + toArm.m30() + toArm.m31() + toArm.m32())) return;
        Cut cut = new Cut(toArm, shown < 12 ? (12 - shown) / 16F : Float.NaN, right);
        PlayerModel parent = renderer.getModel();
        ModelPart arm = right ? parent.rightArm : parent.leftArm;
        List<ModelPart> parts = parent.allParts();
        boolean[] visible = new boolean[parts.size()];
        for (int i = 0; i < visible.length; i++) visible[i] = parts.get(i).visible;
        Map<String, ModelPart> top = ((ModelPartAccess) (Object) parent.root()).gunfeel$children();
        List<ModelPart> moved = new ArrayList<>(top.size());
        List<PartPose> movedPose = new ArrayList<>(top.size());
        PartPose armPose = null;
        try {
            // as LivingEntityRenderer does before its layers (NTM's mixins hide the skin's layers under its suits)
            parent.setupAnim(state);
            armPose = arm.storePose();
            arm.resetPose();
            for (ModelPart p : top.values()) {
                if (p == arm) continue;
                movedPose.add(p.storePose());
                moved.add(p);
                p.visible = false;
                p.y += AWAY;
            }
            arm.visible = true;
            SubmitNodeCollector only = (SubmitNodeCollector) wrap(collector, SubmitNodeCollector.class, cut);
            Object[] worn = worn(owner.get());
            for (RenderLayer layer : ((LivingEntityRendererAccess) renderer).gunfeel$layers()) {
                if (skipped(layer)) continue;
                layer(m, layer.getClass(), worn, pose -> layer.submit(pose, only, light, state, state.yRot, state.xRot));
            }
        } finally {
            for (int i = 0; i < moved.size(); i++) moved.get(i).loadPose(movedPose.get(i));
            if (armPose != null) arm.loadPose(armPose);
            for (int i = 0; i < visible.length; i++) parts.get(i).visible = visible[i];
        }
    }

    // in how many frames in a row a layer may throw with the same armour on before the arms leave it out (until the
    // player leaves the world): a failure in the first frames, before the player's data came, is tried again, and a frame
    // it draws in starts the count anew. A frame counts once, whether the layer threw on one arm or on both
    static final int TRIES = 3;

    // the frames of the gun in hand (newFrame); the render thread's alone, as FAILED and WARNED
    private static long frame;

    // a layer's failures by the armour worn: the frames in a row it threw in and the last of them; cleared when the
    // player leaves the world
    private static final Map<Failed, Fails> FAILED = new java.util.HashMap<>();

    private record Fails(int frames, long last) {
    }

    // One layer on the arm at the arm's pose m. Each layer gets a stack of its own: one that throws between its own push
    // and pop, or pops more than it pushed, leaves the layers after it their pose all the same. False: left out, or it
    // threw.
    static boolean layer(Matrix4f m, Class<?> type, Object[] worn, java.util.function.Consumer<PoseStack> submit) {
        settle();
        Failed key = new Failed(type, worn);
        Fails fails = FAILED.get(key);
        if (fails != null && fails.frames() >= TRIES) return false;
        PoseStack pose = new PoseStack();
        pose.mulPose(m);
        try {
            submit.accept(pose);
            return true;
        } catch (Throwable t) {
            // this frame counted already (the other arm); the frame before it threw too; or anew
            int n = fails == null || fails.last() < frame - 1 ? 1 : fails.last() == frame ? fails.frames() : fails.frames() + 1;
            FAILED.put(key, new Fails(n, frame));
            if (WARNED.add(type)) GunFeel.LOGGER.warn("armArmor: layer {} failed on the arm", type.getName(), t);
            if (n == TRIES) GunFeel.LOGGER.warn("armArmor: layer {} failed on the arm in {} frames in a row with this armour on, left out of the arms until the world is left",
                    type.getName(), TRIES);
            return false;
        }
    }

    // a layer and the armour worn when it threw (the items in the four armour slots): the same layer with other armour
    // on is tried anew
    private record Failed(Class<?> layer, Object[] worn) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Failed f && f.layer == layer && java.util.Arrays.equals(f.worn, worn);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(layer) * 31 + java.util.Arrays.hashCode(worn);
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

    // A collector that passes on only what lands on the arm: models drawn by their arm alone, other geometry through
    // the cut. Text, items, shadows and the rest are dropped.
    private static Object wrap(OrderedSubmitNodeCollector target, Class<?> type, Cut cut) {
        InvocationHandler h = (proxy, method, args) -> {
            String name = method.getName();
            if (method.getDeclaringClass() == Object.class) {
                return switch (name) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> "ArmLayers.only";
                };
            }
            if (name.equals("order") && target instanceof SubmitNodeCollector c)
                return wrap(c.order((Integer) args[0]), OrderedSubmitNodeCollector.class, cut);
            if (name.equals("submitModel") && !method.isDefault() && args.length == 10) {
                model(target, cut, (Model<?>) args[0], args[1], (PoseStack) args[2], (RenderType) args[3], (Integer) args[4],
                        (Integer) args[5], (Integer) args[6], (TextureAtlasSprite) args[7]);
                return null;
            }
            if (name.equals("submitCustomGeometry") && args.length == 3) {
                // a part moved away (a helmet, the body): not built at all; what is left is cut vertex by vertex
                if (far(cut, ((PoseStack) args[0]).last().pose(), 0F, 0F, 0F)) return null;
                RenderType type0 = (RenderType) args[1];
                SubmitNodeCollector.CustomGeometryRenderer r = (SubmitNodeCollector.CustomGeometryRenderer) args[2];
                target.submitCustomGeometry((PoseStack) args[0], type0, (p, buffer) -> cut.run(buffer, type0, b -> r.render(p, b)));
                return null;
            }
            // the other submitModel / submitModelPart forms end in the one above
            if (method.isDefault() && name.startsWith("submitModel")) return InvocationHandler.invokeDefault(proxy, method, args);
            return none(method.getReturnType());
        };
        return Proxy.newProxyInstance(ArmLayers.class.getClassLoader(), new Class<?>[] {type}, h);
    }

    // a point of a submitted pose beyond KEEP from the arm
    private static boolean far(Cut cut, Matrix4f pose, float x, float y, float z) {
        return ArmLayerClip.far(cut.toArm, pose, x, y, z);
    }

    private static Object none(Class<?> t) {
        if (t == boolean.class) return false;
        if (t == int.class) return 0;
        if (t == long.class) return 0L;
        if (t == float.class) return 0F;
        if (t == double.class) return 0.0;
        return null;
    }

    // A model is drawn by its arm alone, as the arm box is: its other parts hidden, the arm in its first pose. One with
    // no arm (a part handed over on its own) goes through the cut whole.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void model(OrderedSubmitNodeCollector target, Cut cut, Model<?> model, Object modelState, PoseStack pose,
            RenderType type, int light, int overlay, int tint, TextureAtlasSprite sprite) {
        String armName = cut.right ? "right_arm" : "left_arm";
        boolean simple = model instanceof Model.Simple;
        if (!simple && !(model instanceof HumanoidModel<?>) && !model.root().hasChild(armName)) return;
        // a part handed over on its own is drawn later as it is then: whether it sits on the arm is read now (a part
        // of the player model other than the arm is hidden and away at this moment), and its pose kept
        PartPose kept = null;
        if (simple) {
            ModelPart part = model.root();
            if (!part.visible) return;
            if (far(cut, pose.last().pose(), part.x / 16F, part.y / 16F, part.z / 16F)) return;
            kept = part.storePose();
        }
        PartPose simplePose = kept;
        target.submitCustomGeometry(pose, type, (p, buffer) -> cut.run(buffer, type, b -> draw(model, modelState, simplePose,
                b, p, cut, armName, light, overlay, tint, sprite)));
    }

    // a model's drawing, run later in the batch flush: a failure there turns armArmor off instead of ending the game
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void draw(Model<?> model, Object modelState, PartPose simplePose, VertexConsumer b, PoseStack.Pose p, Cut cut,
            String armName, int light, int overlay, int tint, TextureAtlasSprite sprite) {
        if (failed) return;
        try {
            VertexConsumer out = sprite == null ? b : sprite.wrap(b);
            PoseStack at = new PoseStack();
            at.last().set(p);
            if (model instanceof Model.Simple) {
                ModelPart part = model.root();
                PartPose now = part.storePose();
                part.loadPose(simplePose);
                try {
                    model.renderToBuffer(at, out, light, overlay, tint);
                } finally {
                    part.loadPose(now);
                }
                return;
            }
            ((Model) model).setupAnim(modelState);
            // as vanilla draws a model: mods hide parts through NeoForge's hook
            var shown = net.neoforged.neoforge.client.ClientHooks.updateModelVisibility(model, modelState);
            ModelPart root = model.root();
            ModelPart arm = model instanceof HumanoidModel<?> hm ? (cut.right ? hm.rightArm : hm.leftArm) : root.getChild(armName);
            Map<String, ModelPart> top = ((ModelPartAccess) (Object) root).gunfeel$children();
            List<ModelPart> hidden = new ArrayList<>(top.size());
            for (ModelPart part : top.values()) {
                if (part != arm && part.visible) {
                    part.visible = false;
                    hidden.add(part);
                }
            }
            arm.resetPose();
            try {
                root.render(at, out, light, overlay, tint);
            } finally {
                for (ModelPart part : hidden) part.visible = true;
                net.neoforged.neoforge.client.ClientHooks.resetVisibility(shown);
            }
        } catch (Throwable t) {
            failed = true;
            GunFeel.LOGGER.warn("armArmor: {} failed on the arm, armour on the arms is off", model.getClass().getName(), t);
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

        void run(VertexConsumer buffer, RenderType type, java.util.function.Consumer<VertexConsumer> draw) {
            PrimitiveTopology mode = type.primitiveTopology();
            int n = mode == PrimitiveTopology.QUADS ? 4 : mode == PrimitiveTopology.TRIANGLES ? 3 : 0;
            if (n == 0 || failed) return;
            long t0 = System.nanoTime();
            try {
                Clip clip = new Clip(n);
                draw.accept(clip);
                // a model that failed half drawn (draw) sends nothing on: no part of it, no vertex left unfinished
                if (!failed) clip.flush(buffer, this, type);
            } catch (Throwable t) {
                // run in the batch flush: a failure turns armArmor off instead of ending the game
                failed = true;
                GunFeel.LOGGER.warn("armArmor: drawing on the arm failed, armour on the arms is off", t);
            }
            nanos += System.nanoTime() - t0;
        }
    }

    // The vertices as they come (core's ArmLayerClip holds them), then sent on primitive by primitive: dropped far from
    // the arm, cut at its cut. It is its own Out too, to the layer's buffer (no object a flush)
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
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            inFull(x, y, z, color, u, v, overlay, light, nx, ny, nz);
        }

        // the layer's buffer, and the vertex begun last in it, while a flush sends on; held for the Clip's life (one
        // layer in one frame): a Clip kept longer must clear them after flush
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
