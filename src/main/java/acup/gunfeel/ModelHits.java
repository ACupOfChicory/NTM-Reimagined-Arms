package acup.gunfeel;

import static acup.gunfeel.ModelHitZones.*;
import acup.gunfeel.ModelTurns.Turn;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ModelHits {
    public static final int RANGE = 96, MAX_UPDATES = 16, INTERVAL = 2, MAX_SYNC_AGE = 5;
    public static final class ShotContext extends ModelHitsBase.ShotContext<ServerPlayer> {
        private ShotContext(ServerPlayer player,double travel){super(player,travel);}
    }

    public static ShotContext beginShot(Entity owner) {
        return (ShotContext)BASE.beginShot(owner);
    }
    public static ShotContext beginProjectile(Entity owner,double travel) {
        return (ShotContext)BASE.beginProjectile(owner,travel);
    }
    public static void endShot(ShotContext previous){
        BASE.endShot(previous);
    }

    /** the stand: ticks since the server's pose of {@code target} was caught, -1 for none */
    static synchronized long poseAge(Entity target) {
        return BASE.poseAge(target);
    }

    /** the stand: where a shot of the running shooter finds the mob's model (its place moved on from the shooter's view) */
    static synchronized Vec3 standOrigin(Entity target) {
        return Vecs.mc(BASE.standOrigin(target));
    }

    /** the stand (BlastStand's hits): the mob's way on from a pose as it was before (a grounded mob's gravity, an old way kept) */
    static volatile boolean standOldVelocity;

    public static double contactTime(Entity target,Vec3 point){
        return BASE.contactTime(target,point==null?null:Vecs.of(point));
    }

    private ModelHits() {}

    // What the target wears, on its hitbox (WornGear): on unless the server turns modelHitboxesWorn off. Armor: an
    // equippable for its slot, vanilla's (HumanoidArmorLayer) or a mod's that draws its own model (NTM's suits); not a
    // glider (the elytra) or a block. On the head a skull or another block as CustomHeadLayer draws it.
    static WornGear.Worn worn(Entity target) {
        if(!(target instanceof LivingEntity living) || !ReaimTimes.flag("modelHitboxesWorn",true)) return WornGear.Worn.NOTHING;
        return new WornGear.Worn(wornHead(living),armor(living,net.minecraft.world.entity.EquipmentSlot.CHEST),
                armor(living,net.minecraft.world.entity.EquipmentSlot.LEGS),armor(living,net.minecraft.world.entity.EquipmentSlot.FEET));
    }
    private static boolean armor(LivingEntity living,net.minecraft.world.entity.EquipmentSlot slot) {
        var stack=living.getItemBySlot(slot);
        //? if >=26 {
        if(stack.isEmpty() || stack.has(net.minecraft.core.component.DataComponents.GLIDER)
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem) return false;
        var equippable=stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        return equippable!=null && equippable.slot()==slot;
        //?} else {
        /*// 1.21.1: no glider or equippable components: the elytra, and the Equipable items
        if(stack.isEmpty() || stack.is(net.minecraft.world.item.Items.ELYTRA)
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem) return false;
        var equippable=net.minecraft.world.item.Equipable.get(stack);
        return equippable!=null && equippable.getEquipmentSlot()==slot;
        *///?}
    }
    private static WornGear.Head wornHead(LivingEntity living) {
        var stack=living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if(stack.isEmpty()) return WornGear.Head.NONE;
        if(armor(living,net.minecraft.world.entity.EquipmentSlot.HEAD)) return WornGear.Head.ARMOR;
        if(stack.getItem() instanceof net.minecraft.world.item.BlockItem block)
            return !(block.getBlock() instanceof net.minecraft.world.level.block.AbstractSkullBlock skull)?WornGear.Head.BLOCK
                    :skull.getType()==net.minecraft.world.level.block.SkullBlock.Types.DRAGON?WornGear.Head.DRAGON:WornGear.Head.SKULL;
        return WornGear.Head.NONE;
    }
    // The mod's bots (BotLooks: the mobs the AI drives, NTM's FBI agent and test dummy): hit where the body and the armour are
    // drawn, what they wear growing no box (an agent's glass block on the head made its head 10 px instead of 8). A
    // shot on a piece of armour is a shot in the part under it (armourZone): a helmet the head, a sleeve, a legging or
    // a boot the limb, a chestplate the body. The head and limb zones grown by the armour (not by a block or a skull on
    // the head) are for armour not caught as a layer's draw: grown, the zones of neighbouring parts overlap a pixel or
    // two (a chestplate's lower edge in the thigh's), where the piece hit tells them apart.
    static boolean bodyOnly(Entity target) {
        return acup.gunfeel.ai.BotLooks.animated(target);
    }

    // the game's points into core's (ModelHitZones): a shot in the model's frame
    static Zone armourZone(List<ModelBox> boxes,Vec3 local) {
        return ModelHitZones.armourZone(boxes,local.x,local.y,local.z);
    }

    static ModelBox partAt(List<ModelBox> boxes,Vec3 local) {
        return ModelHitZones.partAt(boxes,local.x,local.y,local.z);
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] SUIT_SLOTS={net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET};

    /**
     * which slots hold an NTM piece (a suit's group counts only under its piece: an NTM mob's own model may have a
     * "Head"); one shared array of falses when none does
     */
    static boolean[] ntmWorn(LivingEntity target) {
        boolean[] out=null;
        for(int i=0;i<4;i++) {
            var stack=target.getItemBySlot(SUIT_SLOTS[i]);
            if(stack.isEmpty()) continue;
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            if(id==null || !id.getNamespace().equals("hbm")) continue;
            if(out==null) out=new boolean[4];
            out[i]=true;
        }
        return out==null?NONE_WORN:out;
    }

    /**
     * Whose armour, caught as its layer's draws, is the part under it (armourZone): the bots always; every other mob
     * and a player with modelHitboxesSuits. Grown, a helmet's head zone reached a pixel past the neck into the
     * chestplate's collar (SECURITY, CMB, Schrabidium: 6 % of the shots on a husk's body taken for the head). Only on
     * a humanoid model: armourPartZone knows a person's parts, a horse's armoured legs would be its body.
     */
    static boolean layered(Entity target,List<ModelBox> boxes) {
        return BASE.layered(target,boxes);
    }
    public static boolean enabled() {
        return (!MobBenchMetrics.ENABLED || MobBenchMetrics.mode!=0)
                && acup.gunfeel.compat.Feature.MODEL_HITBOXES.on() && ReaimTimes.flag("modelHitboxes", true);
    }

    public static synchronized void receive(ServerPlayer observer, ModelPosePayload p) {
        long started=MobBenchMetrics.start();
        try { receiveTimed(observer,p); }
        finally { if(MobBenchMetrics.ENABLED) MobBenchMetrics.server.add(System.nanoTime()-started); }
    }

    private static void receiveTimed(ServerPlayer observer, ModelPosePayload p) {
        BASE.receive(observer,p.entity(),p.uuid(),p.x(),p.y(),p.z(),p.yaw(),p.boxes());
    }

    public static double radius(Entity target) {
        return BASE.radius(target);
    }

    public static synchronized void put(Level level, LivingEntity target, float yaw, List<ModelBox> boxes) {
        BASE.put(level,target,yaw,boxes);
    }

    // Явная отметка захвата также позволяет воспроизвести пропуск кадров в серверном стенде.
    static synchronized void putAt(Level level, LivingEntity target, float yaw, List<ModelBox> boxes, long tick) {
        BASE.putAt(level,target,yaw,boxes,tick);
    }

    // Пропуск рендера не меняет модель сущности. Следим за корнем раз в игровой тик,
    // не запуская рендерер или анимацию, и удаляем только действительно несовместимые позы.
    public static synchronized void tick(Level level) {
        if (level instanceof ServerLevel server) for (ServerPlayer p : server.players())
            BASE.walked(p, p.getVehicle() instanceof LivingEntity mount && mount.shouldRiderSit() ? mount.yBodyRot : Float.NaN, p.attackAnim > 0);
        BASE.tick(level);
    }

    /** the server's own body of a player, for this tick, unless a client's pose of them is fresh (PlayerBodies) */
    static synchronized void build(Level level, LivingEntity target, float yaw, java.util.function.Supplier<List<ModelBox>> boxes) {
        BASE.build(level,target,yaw,boxes);
    }

    static synchronized void unbuild(Level level) {
        BASE.unbuild(level);
    }

    /** which way the server takes a player's body to be turned */
    static synchronized float bodyTurn(ServerPlayer p) {
        return BASE.bodyTurn(p);
    }

    /** the stand's: from the start */
    static synchronized void forgetTurns() {
        BASE.forgetTurns();
    }

    /** the game tick the pose kept for this entity was caught, or Long.MIN_VALUE: none */
    public static synchronized long caught(Level level, Entity target) {
        return BASE.caught(level,target);
    }

    /** drops the pose kept for this entity if it is the one caught at this tick (a server's own: AiLean) */
    public static synchronized void forget(Level level, Entity target, long tick) {
        BASE.forget(level,target,tick);
    }

    public static synchronized void clear(Level level) {
        BASE.clear(level);
    }

    public static synchronized List<Entity> candidates(Level level, Entity except, List<Entity> original, AABB area,
            java.util.function.Predicate<Entity> filter) {
        return BASE.candidates(level,except,original,area,filter);
    }

    // what it wore when the pose was caught: the armor layers (a wolf's or horse's body armor and a saddle too) are in
    // the boxes, so a pose outlives no change of them
    private static List<Object> gear(Entity target) {
        if(!(target instanceof LivingEntity living)) return List.of();
        return List.of(living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem(),
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem(),
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).getItem(),
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).getItem(),
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).getItem(),
                //? if >=26 {
                living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE).getItem());
                //?} else {
                /*// 1.21.1: no saddle slot, a saddle is the animal's flag
                living instanceof net.minecraft.world.entity.Saddleable s && s.isSaddled() ? net.minecraft.world.item.Items.SADDLE : net.minecraft.world.item.Items.AIR);
                *///?}
    }

    // F3+B получает ровно ту же позу и те же проверки актуальности, что пересечение луча.
    public static synchronized boolean hasPose(Entity target) {
        return BASE.hasPose(target);
    }
    public static synchronized ModelHeads.Hit head(Entity target,Vec3 point) {
        return BASE.head(target,point==null?null:Vecs.of(point));
    }

    /** a point on a limb is on a leg, not an arm */
    static synchronized boolean leg(Entity target,Vec3 point) {
        return BASE.leg(target,point==null?null:Vecs.of(point));
    }
    static synchronized boolean limb(Entity target,Vec3 point) {
        return BASE.limb(target,point==null?null:Vecs.of(point));
    }
    public static synchronized List<HeadZone> headZones(Entity target) {
        return BASE.headZones(target);
    }
    /** the stand (BotStand): the limb zones in the world, as limb() takes them (grown with what is worn) */
    static synchronized acup.gunfeel.guard.HeadShape headShape(Entity target) {
        return BASE.headShape(target);
    }
    static synchronized List<HeadZone> standLimbZones(Entity target) {
        return BASE.standLimbZones(target);
    }
    // Зона в мир: коробка, плоскости и кубы (pieces) — одним поворотом на angle и сдвигом в position.
    static HeadZone world(HeadZone zone,double angle,Vec3 position) {
        return ModelHitsBase.world(zone,angle,position.x,position.y,position.z);
    }
    private static ModelBox world(ModelBox box,double cos,double sin,Vec3 position) {
        return ModelTurns.world(box,cos,sin,position.x,position.y,position.z);
    }
    // Стенд и взрыв по частям (BlastParts): части позы в мире (без надетого, как worldBoxes) и размечена ли каждая головой и конечностью — сама
    // коробка зоны или куб коробки вокруг кубов части (HeadZone.pieces). По самой коробке, не по имени: у части
    // одного имени размечены бывают не все коробки (camel_husk: root/body/head трижды, зоны у двух).
    record StandPart(ModelBox box,boolean head,boolean limb) implements ModelHitsBase.StandPart {}
    static synchronized List<StandPart> standParts(Entity target) {
        return parts(BASE.standParts(target));
    }
    // The parts of a mob's pose in the model's frame with their head and limb marks (ModelHeads finds them slowly), kept
    // while its boxes and turn are the same: a client sends a mob's new pose every dozen ticks or so in a crowd, a
    // leaning bot puts the same boxes each tick, the mob moves and turns every tick. memo: what a caller works out of the
    // parts once per pose (BlastParts: which count and their shares).
    static final class StandCache extends ModelHitsBase.StandCache<StandPart> {
        StandCache(List<ModelBox> boxes,float yaw,boolean sheared,List<StandPart> parts) {
            super(boxes,yaw,sheared,parts);
        }
    }
    // a pose's parts and the turn and place that put them in the world now
    record StandPose(StandCache cache,double cos,double sin,Vec3 position) {
        List<StandPart> parts() {return cache.parts;}
        ModelBox world(ModelBox box) {return ModelHits.world(box,cos,sin,position);}
    }
    static synchronized StandPose standPose(Entity target) {
        return BASE.standPose(target,(cache,cos,sin,e,x,y,z)->new StandPose((StandCache)cache,cos,sin,e.position()));
    }

    public static synchronized ModelHeads.Resolution headResolution(Entity target) {
        return BASE.headResolution(target);
    }
    public static synchronized List<Vec3d[]> outlines(Entity target) {
        return BASE.outlines(target);
    }

    // Стенд: привязка конечностей по той же позе, что у headResolution.
    static synchronized ModelHeads.Resolution limbResolution(Entity target) {
        return BASE.limbResolution(target);
    }
    // Стенд: части позы в кадре, где HeadProfiles.bind сравнивает их с разметкой (центр повёрнут на yaw позы),
    // и вершины сетки части в том же кадре.
    record ProfilePart(HeadProfiles.Ref ref,List<Vec3d> vertices) implements ModelHitsBase.ProfilePart {}
    static synchronized List<ProfilePart> profileParts(Entity target) {
        return profiles(BASE.profileParts(target));
    }
    public static synchronized List<ModelBox> worldBoxes(Entity target) {
        return BASE.worldBoxes(target);
    }

    public static synchronized Optional<Vec3> clip(Entity target, Vec3 from, Vec3 to, AABB fallback) {
        var point=BASE.clip(target,Vecs.of(from),Vecs.of(to));
        if(point==ModelHitsBase.FALLBACK) return fallback.contains(from)?Optional.of(from):fallback.clip(from,to);
        return point==null?Optional.empty():Optional.of(Vecs.mc(point));
    }

    // how a mob's renderer turns it: ModelTurns.Turn; core's turnAngle and the game's fields for it
    private static final ClassValue<Turn> TURNS=new ClassValue<>() {
        @Override protected Turn computeValue(Class<?> type) { return turn(type); }
    };
    static Turn turn(Class<?> type) {
        if(com.hbm.entity.mob.botprime.WormBaseNTEntity.class.isAssignableFrom(type)) return Turn.WORM;
        if(com.hbm.entity.mob.PlasticBagEntity.class.isAssignableFrom(type)) return Turn.YAW_BACK;
        if(com.hbm.entity.mob.FBIDroneEntity.class.isAssignableFrom(type)) return Turn.FIXED;
        if(com.hbm.entity.mob.UFOEntity.class.isAssignableFrom(type)) return Turn.SPIN;
        if(com.hbm.entity.mob.HunterChopperEntity.class.isAssignableFrom(type)) return Turn.YAW;
        return Turn.BODY;
    }
    // yaw: the turn the pose was drawn at (the client's body; the drawn yRot for YAW, YAW_BACK, takenYaw); bodyYaw, yRot,
    // age: this side's when the pose came in.
    // age is the mob's tickCount, which RenderUFO spins by; the client's game time jumps with the server's time packets.
    static double turnAngle(LivingEntity target, float yaw, float bodyYaw, float yRot, int age) {
        return ModelTurns.turnAngle(TURNS.get(target.getClass()), target.level().isClientSide(), target.yBodyRot, target.getYRot(),
                target.tickCount, yaw, bodyYaw, yRot, age);
    }
    // The angle a client takes a pose at: its body, or for a mob drawn by its yRot (YAW, YAW_BACK) the yRot its renderer
    // turned it by. The client's body is not sent, and a mob that stands keeps it up to 50 degrees off its yRot
    // (LivingEntity.tickHeadTurn): a pose taken at that body would be turned on the server by the gap as well.
    public static float takenYaw(LivingEntity e, float body, float partial) {
        Turn t = TURNS.get(e.getClass());
        return t == Turn.YAW || t == Turn.YAW_BACK ? Mth.rotLerp(partial, e.yRotO, e.getYRot()) : body;
    }

    @SuppressWarnings("unchecked")
    private static List<StandPart> parts(List<ModelHitsBase.StandPart> parts) {return (List<StandPart>)(List<?>)parts;}
    @SuppressWarnings("unchecked")
    private static List<ProfilePart> profiles(List<ModelHitsBase.ProfilePart> parts) {return (List<ProfilePart>)(List<?>)parts;}

    private static String pointString(Vec3d point) {return "("+point.x()+", "+point.y()+", "+point.z()+")";}

    static final ModelHitsBase<Level,Entity,ServerPlayer> BASE=new ModelHitsBase<>() {
        @Override protected ServerPlayer player(Entity owner) {return owner instanceof ServerPlayer player?player:null;}
        @Override protected ModelHitsBase.ShotContext<ServerPlayer> shotContext(ServerPlayer player,double travel) {return new ModelHits.ShotContext(player,travel);}
        @Override protected Level level(Entity target) {return target.level();}
        @Override protected Entity entity(Level level,int id) {return level.getEntity(id);}
        @Override protected long time(Level level) {return level.getGameTime();}
        @Override protected boolean client(Level level) {return level.isClientSide();}
        @Override protected int id(Entity target) {return target.getId();}
        @Override protected UUID uuid(Entity target) {return target.getUUID();}
        @Override protected boolean alive(Entity target) {return target.isAlive();}
        @Override protected boolean living(Entity target) {return target instanceof LivingEntity;}
        @Override protected double x(Entity target) {return target.position().x;}
        @Override protected double y(Entity target) {return target.position().y;}
        @Override protected double z(Entity target) {return target.position().z;}
        @Override protected double oldX(Entity target) {return target.xo;}
        @Override protected double oldY(Entity target) {return target.yo;}
        @Override protected double oldZ(Entity target) {return target.zo;}
        @Override protected float bodyYaw(Entity target) {return ((LivingEntity)target).yBodyRot;}
        @Override protected float yRot(Entity target) {return target.getYRot();}
        @Override protected int age(Entity target) {return target.tickCount;}
        @Override protected Object posture(Entity target) {return target.getPose();}
        @Override protected float width(Entity target) {return target.getBbWidth();}
        @Override protected float height(Entity target) {return target.getBbHeight();}
        @Override protected float eyeHeight(Entity target) {return ((LivingEntity)target).getEyeHeight();}
        @Override protected List<Object> gear(Entity target) {return ModelHits.gear(target);}
        @Override protected WornGear.Worn worn(Entity target) {return ModelHits.worn(target);}
        @Override protected boolean[] ntmWorn(Entity target) {return ModelHits.ntmWorn((LivingEntity)target);}
        @Override protected boolean bodyOnly(Entity target) {return ModelHits.bodyOnly(target);}
        @Override protected String key(Entity target) {return ModelHeadKeys.key(target);}
        @Override protected boolean limbEligible(Entity target) {return LimbPolicy.eligible(target.getType());}
        @Override protected boolean visible(Entity target,ModelBox box) {return ModelWool.visible(target,box);}
        @Override protected boolean sheared(Entity target) {return target instanceof net.minecraft.world.entity.animal.sheep.Sheep sheep && sheep.isSheared();}
        @Override protected List<ModelBox> filter(Entity target,List<ModelBox> boxes) {return PlaneHitPolicy.filter((LivingEntity)target,AvatarHitPolicy.filter((LivingEntity)target,boxes));}
        @Override protected Entity parent(Entity target) {return ModelPartEntities.parent(target);}
        @Override protected Entity[] parts(Entity target) {return ModelPartEntities.parts(target);}
        @Override protected boolean dragon(Entity target) {return target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;}
        @Override protected Entity[] dragonParts(Entity target) {return ((net.minecraft.world.entity.boss.enderdragon.EnderDragon)target).getSubEntities();}
        @Override protected boolean dragonPart(Entity target) {return target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;}
        @Override protected Entity dragonParent(Entity target) {return ((net.minecraft.world.entity.boss.enderdragon.EnderDragonPart)target).parentMob;}
        @Override protected boolean dragonBelongs(Entity part,ModelBox box,Vec3d center) {
            var dragonPart=(net.minecraft.world.entity.boss.enderdragon.EnderDragonPart)part;
            return DragonModelParts.belongs(dragonPart.parentMob,dragonPart,box,Vecs.mc(center));
        }
        @Override protected boolean intersects(Entity target,double radius,Object area) {return target.getBoundingBox().inflate(radius).intersects((AABB)area);}
        @Override protected ModelBox region(Entity target,Vec3d offset) {
            var region=target.getBoundingBox().move(offset.x(),offset.y(),offset.z());
            if(region.getXsize()<=0 || region.getYsize()<=0 || region.getZsize()<=0) return null;
            return ModelHitsBase.region(region.minX,region.minY,region.minZ,region.getXsize(),region.getYsize(),region.getZsize());
        }
        @Override protected Turn turn(Entity target) {return TURNS.get(target.getClass());}
        @Override protected boolean enabled() {return ModelHits.enabled();}
        @Override protected boolean standOldVelocity() {return standOldVelocity;}
        @Override protected Vec3d oldVelocity(Entity target) {return Vecs.of(target.getDeltaMovement());}
        @Override protected int maxBoxes() {return ModelPosePayload.MAX_BOXES;}
        @Override protected double distanceToSqr(Entity from,Entity to) {return from.distanceToSqr(to);}
        @Override protected ModelHitsBase.StandPart standPart(ModelBox box,boolean head,boolean limb) {return new ModelHits.StandPart(box,head,limb);}
        @Override protected ModelHitsBase.StandCache<? extends ModelHitsBase.StandPart> standCache(List<ModelBox> boxes,float yaw,boolean sheared,List<ModelHitsBase.StandPart> parts) {
            return new ModelHits.StandCache(boxes,yaw,sheared,ModelHits.parts(parts));
        }
        @Override protected ModelHitsBase.ProfilePart profilePart(HeadProfiles.Ref ref,List<Vec3d> vertices) {return new ModelHits.ProfilePart(ref,vertices);}
        @Override protected void packetReceived() {ModelHitLog.count("server","packet_received");}
        @Override protected void logDisabled(ServerPlayer observer,int packetEntity) {
            ModelHitLog.event("server", "disabled", observer, () -> "packet_entity=" + packetEntity);
        }
        @Override protected void logRateRejected(ServerPlayer observer,long[] rate,long tick) {
            ModelHitLog.event("server", "rate_rejected", observer, () -> "packets=" + rate[1] + " tick=" + tick);
        }
        @Override protected void logTargetRejected(ServerPlayer observer,Entity target,int packetEntity,UUID packetUuid,
                double x,double y,double z,float yaw,List<ModelBox> boxes) {
            ModelHitLog.event("server", "target_rejected", target, () -> "observer=" + observer.getId()
                    + " packet_entity=" + packetEntity + " packet_uuid=" + packetUuid
                    + " target_uuid=" + (target == null ? null : target.getUUID())
                    + " alive=" + (target != null && target.isAlive())
                    + " distance2=" + (target == null ? -1 : observer.distanceToSqr(target))
                    + " packet_pos=" + x + "," + y + "," + z
                    + " target_pos=" + (target == null ? null : target.position()) + " yaw=" + yaw + " cubes=" + boxes.size());
        }
        @Override protected acup.gunfeel.guard.PoseCheck.Whose whose(Entity target) {
            var living=(LivingEntity)target;
            // a sleeping or lying one's box is not its size
            double sized=living.isBaby()?0:ClientHits.lying(target)?living.getScale():ClientHits.sized(target);
            return new acup.gunfeel.guard.PoseCheck.Whose(key(target),target.getBbWidth(),target.getBbHeight(),sized,ClientHits.body(target));
        }
        @Override protected int ping(ServerPlayer player) {return player.connection.latency();}
        @Override protected boolean host(ServerPlayer player) {
            //? if >=26 {
            return player.level().getServer().isSingleplayerOwner(player.nameAndId());
            //?} else {
            /*return player.server.isSingleplayerOwner(player.getGameProfile());
            *///?}
        }
        @Override protected long now() {return ClientHits.GAME.now();}
        @Override protected void logPoseRefused(ServerPlayer observer,Entity target,String why) {
            ModelHitLog.event("server", "pose_refused", target, () -> "observer="+observer.getId()+" why="+why);
        }
        @Override protected void logGeometryRejected(Entity target,double radius,List<ModelBox> boxes) {
            ModelHitLog.event("server", "geometry_rejected", target, () -> "radius=" + radius + " invalid_cube="
                    + boxes.stream().filter(b -> !b.valid(radius)).findFirst().orElse(null));
        }
        @Override protected void accepted(Entity target,float yaw,List<ModelBox> filtered) {
            var living=(LivingEntity)target;
            if(Wiring.checks().mobs()) Wiring.checks().mobAccepted(living, yaw, filtered.stream().filter(b -> ModelWool.visible(living,b)).toList());
        }
        @Override protected void logAccepted(ServerPlayer observer,Entity target,List<ModelBox> boxes,long tick,double x,double y,double z) {
            ModelHitLog.event("server", "accepted", target, () -> "observer=" + observer.getId() + " cubes=" + boxes.size()
                + " tick=" + tick + " rendered=" + x + "," + y + "," + z
                + " authority=" + target.position() + " first_cube=" + boxes.getFirst());
        }
        @Override protected void logFallback(Entity target,ModelHitsBase.PoseAt p,Vec3d from,Vec3d to) {
            ModelHitLog.event(target.level().isClientSide() ? "client" : "server", "clip_fallback", target,
                    () -> "enabled=" + enabled() + " has_pose=" + (p != null) + " age=" + (p == null ? -1 : target.level().getGameTime() - p.tick())
                            + " uuid_matches=" + (p != null && p.entity().equals(target.getUUID()))
                            + " stored_pose=" + (p == null ? null : p.pose()) + " current_pose=" + target.getPose()
                            + " stored_size=" + (p == null ? "none" : p.width() + "," + p.height())
                            + " current_size=" + target.getBbWidth() + "," + target.getBbHeight()
                            + " displacement2=" + (p == null ? -1 : target.position().distanceToSqr(p.x(),p.y(),p.z()))
                            + " from=" + pointString(from) + " to=" + pointString(to));
        }
        @Override protected void logClip(Entity target,ModelHitsBase.PoseAt p,double nearest,String part,Vec3d rootOrigin,Entity root,Vec3d from,Vec3d to) {
            final double at=nearest;
            final String name=part;
            ModelHitLog.event(target.level().isClientSide() ? "client" : "server", "clip_model", target,
                    () -> "result=" + (Double.isFinite(at) ? "hit" : "miss") + " part=" + name + " t=" + at
                            + " cubes=" + p.boxes().size() + " age=" + (target.level().getGameTime() - p.tick())
                            + " shooter=" + (shooter()==null?"none":shooter().getId())
                            + " origin=" + pointString(rootOrigin) + " authority=" + root.position()
                            + " from=" + pointString(from) + " to=" + pointString(to));
        }
        @Override protected void worldLog(Entity target,Vec3d from,Vec3d to,String part,double nearest,ModelHitsBase.PoseAt p) {
            if (WorldLog.on(target.level()) && !from.equals(to)) WorldLog.at(target.level(), -1, "model_hit", "target", target.getId(),
                "part", part, "result", Double.isFinite(nearest) ? "hit" : "miss", "age", target.level().getGameTime() - p.tick());
        }
    };
}
