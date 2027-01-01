package acup.ntmarms;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import com.hbm.render.loader.GroupObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Контекст переносится вместе с настоящим отложенным draw callback. Повторного рендера нет.
public final class NtmMeshHits {
    public static Runnable gpuFlush=() -> {};
    private record Frame(LivingEntity entity, EntityRenderState state, Vec3 offset, float yaw,
            LinkedHashSet<ModelBox> boxes,boolean[] incomplete) {}
    private static final ThreadLocal<Frame> SUBMIT = new ThreadLocal<>(), DRAW = new ThreadLocal<>();
    private static final ThreadLocal<net.minecraft.resources.Identifier> DRAW_TEXTURE=new ThreadLocal<>();
    private static boolean drawnOnHead;
    private static final java.util.Map<Frame, Boolean> PENDING = new java.util.IdentityHashMap<>();
    private record ModelKey(Object model,Object state,org.joml.Matrix4f pose) {
        public boolean equals(Object other) { return other instanceof ModelKey k && model==k.model && state==k.state && pose.equals(k.pose); }
        public int hashCode() { return 31*(31*System.identityHashCode(model)+System.identityHashCode(state))+pose.hashCode(); }
    }
    private static final java.util.Map<ModelKey,Frame> MODELS=new java.util.HashMap<>();
    // Models a layer draws over the mob's own: the armor (MixinEquipmentLayerModel). Their parts take a
    // layer's name, ".../armor/draws/0", so WornGear leaves them at their drawn size.
    public static final String ARMOR_SUFFIX=LayerParts.ARMOR;
    private static final java.util.Map<Object,String> LAYER_MODELS=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    public static void layerModel(Object model) { LAYER_MODELS.put(model,ARMOR_SUFFIX); }
    // NTM's own head gear is submitted now (MixinHeadGearHits): its parts as models of a part alone (Model.Simple), its meshes
    // as custom geometry; both are drawn later, when this is over
    private static boolean headGear;
    public static void headGear(boolean on) { headGear=on; }
    private static final java.util.Map<Object,ModelSurfaceGeometry> BLOCKS=new java.util.WeakHashMap<>();
    private record Prepared(LivingEntity entity, float yaw, List<ModelBox> boxes,Vec3 origin) {}
    private static final java.util.Map<UUID, Prepared> PREPARED = new java.util.concurrent.ConcurrentHashMap<>();

    private NtmMeshHits() {}

    public static void begin(EntityRenderState state, CameraRenderState camera) {
        SUBMIT.remove();
        if (!ModelHitClient.enabled() || !acup.ntmarms.compat.Feature.MODEL_HITBOXES.on() || !camera.initialized
                || !(state instanceof ModelHitState info) || info.ntmarms$target() == null
                || !ModelHitClient.eligible(info.ntmarms$target())) return;
        LivingEntity entity = info.ntmarms$target();
        Frame frame = new Frame(entity, state, camera.pos.subtract(state.x, state.y, state.z),
                ModelHits.takenYaw(entity, Mth.rotLerp(state.partialTick, entity.yBodyRotO, entity.yBodyRot), state.partialTick),
                new LinkedHashSet<>(),new boolean[1]);
        SUBMIT.set(frame);
    }

    public static void end() { SUBMIT.remove(); headGear=false; }
    /** whether the hits on the model are being taken from the mob now being submitted (ArmorInstances: its pieces measured) */
    public static boolean measuring() { return SUBMIT.get() != null; }

    public static void model(Object state, Object model,PoseStack stack) {
        Frame frame = SUBMIT.get();
        if(frame!=null && headGear) LAYER_MODELS.put(model,LayerParts.HEAD_GEAR);
        if(frame!=null && (headGear || model instanceof EntityModel<?>)) {
            MODELS.put(new ModelKey(model,state,new org.joml.Matrix4f(stack.last().pose())),frame); PENDING.put(frame,Boolean.TRUE);
        }
        if (frame != null && frame.state() == state && !(state instanceof LivingEntityRenderState)
                && model instanceof EntityModel<?> entityModel)
            ((ModelHitState) state).ntmarms$primary(entityModel, null);
    }
    // Все реальные дополнительные EntityModel, а не список известных мобов.
    public static void failed(net.minecraft.client.renderer.feature.ModelFeatureRenderer.Submit<?> submit) {
        var frame=MODELS.get(new ModelKey(submit.model(),submit.state(),new org.joml.Matrix4f(submit.pose().pose())));
        if(frame!=null) frame.incomplete()[0]=true;
    }
    public static boolean prepared(net.minecraft.client.renderer.feature.ModelFeatureRenderer.Submit<?> submit) {
        long started=MobBenchMetrics.start();
        try { return preparedTimed(submit); }
        finally { MobBenchMetrics.add(MobBenchMetrics.GEOMETRY,started); }
    }
    private static boolean preparedTimed(net.minecraft.client.renderer.feature.ModelFeatureRenderer.Submit<?> submit) {
        var frame=MODELS.get(new ModelKey(submit.model(),submit.state(),new org.joml.Matrix4f(submit.pose().pose())));
        var model=submit.model();
        String layer=LAYER_MODELS.get(model);
        if(frame==null || layer==null && !(model instanceof EntityModel<?>)) return false;
        var stack=new PoseStack(); stack.last().set(submit.pose());
        var texture=ModelTextureMask.texture(submit.renderType());
        // The armor's glint and trim are drawn over the armor, on its opaque pixels: its model again with the glint
        // (blended, so taken without a mask: whole cubes, the helmet's 1.5-pixel hat with them) or the trims' atlas
        // (its UVs are the armor's, not the atlas sprite's). Neither adds to the armor.
        if(layer!=null && texture!=null
                && LayerParts.overArmor(texture.getPath())) return true;
        // Слой поверх основной модели (трещины голема) добавляет лишь то,
        // что прозрачно в её собственной текстуре.
        var primary=!submit.renderType().hasBlending() && submit.state() instanceof ModelHitState info
                && info.ntmarms$primary()==model?info.ntmarms$texture():null;
        var base=ModelTextureMask.parts(texture,primary);
        boolean avatar=model instanceof net.minecraft.client.model.player.PlayerModel;
        // a blended layer's cubes are taken whole where they have a volume (not the base's mask): only it looks them up
        boolean whole=!avatar && submit.renderType().hasBlending();
        var access=new ModelPoseCapture.Parts() {
            public List<net.minecraft.client.model.geom.ModelPart.Cube> cubes(net.minecraft.client.model.geom.ModelPart part) { return base.cubes(part); }
            public java.util.Map<String,net.minecraft.client.model.geom.ModelPart> children(net.minecraft.client.model.geom.ModelPart part) { return base.children(part); }
            public ModelCubeGeometry geometry(net.minecraft.client.model.geom.ModelPart.Cube cube) {
                if(!whole) return base.geometry(cube);
                var raw=ModelTextureMask.geometry(cube,null); var b=raw.bounds();
                return b[3]>b[0] && b[4]>b[1] && b[5]>b[2]?raw:base.geometry(cube);
            }
            public boolean custom(net.minecraft.client.model.geom.ModelPart part,String name,PoseStack pose,java.util.List<ModelBox> out,double x,double y,double z) {
                return avatar && SkinLayerGeometry.append(part,name,pose,out,x,y,z);
            }
        };
        var result=ModelPoseCapture.collect(model.root(),stack,frame.offset().x,frame.offset().y,frame.offset().z,
                access);
        if(result.complete()) {
            boolean wool=texture!=null && LayerParts.wool(texture.getPath());
            boolean shell=model instanceof net.minecraft.client.model.monster.slime.SlimeModel && model.root().hasChild("cube")
                    && ModelPoseCapture.ACCESS.cubes(model.root().getChild("cube")).stream().anyMatch(c -> Math.abs(c.maxX-c.minX-8)<1e-5);
            String suffix=layer!=null?layer:LayerParts.suffix(wool,shell,false);
            for(var box:result.boxes()) frame.boxes().add(!suffix.isEmpty()?new ModelBox(box.part()+suffix,
                    box.x(),box.y(),box.z(),box.ux(),box.uy(),box.uz(),box.vx(),box.vy(),box.vz(),box.wx(),box.wy(),box.wz(),box.mesh()):box);
        } else {
            frame.incomplete()[0]=true;
            ModelHitLog.event("client","prepared_geometry_incomplete",frame.entity(),
                    () -> "model="+model.getClass().getName()+" nodes="+result.nodes()+" boxes="+result.boxes().size());
        }
        return true;
    }
    public static void blocks(PoseStack stack,List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts) {
        var frame=SUBMIT.get(); if(frame==null) return;
        long started=MobBenchMetrics.start();
        var geometry=BLOCKS.computeIfAbsent(parts,key -> {
            var data=new java.util.ArrayList<Float>();
            for(var part:parts) {
                var quads=new java.util.ArrayList<>(part.getQuads(null));
                for(var direction:net.minecraft.core.Direction.values()) quads.addAll(part.getQuads(direction));
                for(var quad:quads) for(int i:new int[]{0,1,2,0,2,3}) {
                    var p=quad.position(i); data.add(p.x()); data.add(p.y()); data.add(p.z()); data.add(0F); data.add(0F);
                }
            }
            float[] raw=new float[data.size()]; for(int i=0;i<raw.length;i++) raw[i]=data.get(i);
            return ModelSurfaceGeometry.bake(raw,null);
        });
        var out=new java.util.ArrayList<ModelBox>();
        geometry.append(out,"block_layer",stack.last().pose(),frame.offset().x,frame.offset().y,frame.offset().z);
        frame.boxes().addAll(out); PENDING.put(frame,Boolean.TRUE);
        MobBenchMetrics.add(MobBenchMetrics.GEOMETRY,started);
    }

    // NTM's beams (BeamPronter: the tesla and taint crabs' arcs, the UFO's and the radiation blaze's rays) are light, not
    // the mob. Taken in, a zapping crab's arcs ran its pose past MAX_BOXES, and the whole pose was thrown away.
    static boolean beam(net.minecraft.client.renderer.rendertype.RenderType type) {
        return type==com.hbm.client.render.BeamRenderTypes.ADDITIVE || type==com.hbm.client.render.BeamRenderTypes.ADDITIVE_NO_FOG
                || type==com.hbm.client.render.BeamRenderTypes.LINE;
    }

    public static CustomGeometryRenderer wrap(CustomGeometryRenderer renderer,net.minecraft.client.renderer.rendertype.RenderType type) {
        Frame frame = SUBMIT.get();
        if (frame == null || beam(type)) return renderer;
        PENDING.put(frame, Boolean.TRUE);
        // every mob's custom geometry comes here, NTM's (its suits: com.hbm.client.render) and any other mod's; only
        // NTM's pieces are outlined on their own in F3+B (ModelMesh.grouped)
        boolean ntm=renderer.getClass().getName().startsWith("com.hbm."),onHead=headGear;
        // its glint, over its opaque pixels
        if(onHead && ModelTextureMask.texture(type) instanceof net.minecraft.resources.Identifier t && LayerParts.overArmor(t.getPath())) return renderer;
        return (pose, buffer) -> {
            Frame previous = DRAW.get();
            var previousTexture=DRAW_TEXTURE.get();
            DRAW.set(frame);
            boolean wasOnHead=drawnOnHead;drawnOnHead=onHead;
            DRAW_TEXTURE.set(ModelTextureMask.texture(type));
            int before=frame.boxes().size();
            var captured=SubmittedModelGeometry.of(buffer);
            try {
                renderer.render(pose, captured);
                if(frame.boxes().size()==before) {
                    long started=MobBenchMetrics.start();
                    try {
                        var offset=frame.offset();
                        frame.boxes().addAll(captured.boxes(type.primitiveTopology(),DRAW_TEXTURE.get(),type.hasBlending(),ntm,
                                offset.x,offset.y,offset.z));
                    } catch(RuntimeException ex) {
                        frame.incomplete()[0]=true;
                        ModelHitLog.event("client","submitted_geometry_failed",frame.entity(),() -> ex.toString());
                    }
                    MobBenchMetrics.add(MobBenchMetrics.GEOMETRY,started);
                }
            }
            finally {
                drawnOnHead=wasOnHead;
                if (previous == null) DRAW.remove(); else DRAW.set(previous);
                if(previousTexture==null) DRAW_TEXTURE.remove(); else DRAW_TEXTURE.set(previousTexture);
            }
        };
    }

    public static void group(GroupObject group, PoseStack.Pose pose,com.mojang.blaze3d.vertex.VertexConsumer buffer,float us,float vs,float uo,float vo) {
        Frame frame = DRAW.get();
        if (frame == null || frame.boxes().size() > ModelPosePayload.MAX_BOXES) return;
        if(buffer instanceof SubmittedModelGeometry captured) captured.ignore();
        long started = System.nanoTime();
        var offset = frame.offset();
        var boxes=new java.util.ArrayList<ModelBox>();
        try {
            ModelMeshCapture.geometry(group,DRAW_TEXTURE.get(),us,vs,uo,vo).append(boxes,drawnOnHead?group.name+LayerParts.HEAD_GEAR:group.name,pose.pose(),offset.x,offset.y,offset.z);
            frame.boxes().addAll(boxes);
        } catch(RuntimeException ex) {
            frame.incomplete()[0]=true;
            ModelHitLog.event("client","group_capture_failed",frame.entity(),() -> ex.toString());
        }
        ModelHitClient.captureCost(System.nanoTime() - started);
        if(MobBenchMetrics.ENABLED) MobBenchMetrics.nanos[MobBenchMetrics.GEOMETRY]+=System.nanoTime()-started;
    }

    public static void flush() {
        SUBMIT.remove(); DRAW.remove();
        for (Frame frame : PENDING.keySet()) if (ModelHitClient.eligible(frame.entity()) && !frame.incomplete()[0] && !frame.boxes().isEmpty())
            {
                boolean published=ModelHitClient.publishAt(frame.entity(), frame.yaw(), List.copyOf(frame.boxes()), "rendered_layers",new Vec3(frame.state().x,frame.state().y,frame.state().z));
                if(published && Wiring.checks().mobs()) ModelHitClient.applied(frame.entity());
            }
        PENDING.clear(); MODELS.clear();
        for (var entry : PREPARED.entrySet()) if (PREPARED.remove(entry.getKey(), entry.getValue())) {
            Prepared pose = entry.getValue();
            if (ModelHitClient.eligible(pose.entity()))
                ModelHitClient.publishAt(pose.entity(), pose.yaw(), pose.boxes(), "ntm_flywheel_mesh",pose.origin());
        }
        gpuFlush.run();
    }

    public static void offer(LivingEntity entity, float yaw, List<ModelBox> boxes,org.joml.Vector3f origin) {
        if (PREPARED.size() >= 512 && !PREPARED.containsKey(entity.getUUID())) return;
        PREPARED.put(entity.getUUID(), new Prepared(entity, yaw, List.copyOf(boxes),new Vec3(origin.x,origin.y,origin.z)));
    }

    // SubmittedModelGeometry is NTM's buffer as well (BufferBuilderExtension): not loaded with the hitboxes off for NTM
    public static void clear() {
        SUBMIT.remove(); DRAW.remove(); PENDING.clear(); PREPARED.clear(); MODELS.clear(); BLOCKS.clear();
        if(acup.ntmarms.compat.Feature.MODEL_HITBOXES.on()) SubmittedModelGeometry.clear();
    }
}
