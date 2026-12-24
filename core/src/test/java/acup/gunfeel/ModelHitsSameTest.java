package acup.gunfeel;

import static acup.gunfeel.ModelHitZones.*;
import static org.junit.jupiter.api.Assertions.*;

import acup.gunfeel.ModelTurns.Turn;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// H8: the original store on game stand-ins, against core on the same objects.
@SuppressWarnings({"unused", "unchecked", "all"})
class ModelHitsSameTest {
    private final List<Runnable> restore=new ArrayList<>();
    private static boolean captureTrace=true;
    private static final List<String> trace=new ArrayList<>() {
        @Override public boolean add(String event) {return !captureTrace || super.add(event);}
    };
    private static boolean logging, feature=true, worldLogging;
    private static final List<Fresh> stores=new ArrayList<>();
    private final Map<String,Integer> branches=new TreeMap<>();

    @BeforeEach
    void keepState() throws Exception {
        // the checks the old one did not have are GuardPoseTest's
        acup.gunfeel.guard.GuardSettings.fix(new acup.gunfeel.guard.GuardSettings(acup.gunfeel.guard.GuardSettings.Mode.OFF,0,0,0,0));
        var plane=MeshModelPose.class.getDeclaredMethod("plane",int.class);
        plane.setAccessible(true);
        for(int axis=0;axis<3;axis++) plane.invoke(null,axis);
        keepField(ModelMesh.class,"CACHE");
        keepMap(ModelHeads.class,"CACHE");
        keepMap(HeadProfiles.class,"SHAPES");
        keepMap(HeadProfiles.class,"RENAMES");
        for(var f:ReaimTimes.class.getDeclaredFields()) {
            if(!Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if(Map.class.isAssignableFrom(f.getType()) && !Set.of("INSPECT","BUILTIN").contains(f.getName()))
                keepMap(ReaimTimes.class,f.getName());
            else if(!Modifier.isFinal(f.getModifiers())) keepField(ReaimTimes.class,f.getName());
        }
        keepField(ServerSettings.class,"remote");
        // The reference metrics are stand-ins; the real counters are never touched.
        flags(true,true,true,true);
        profile("test:marked");
    }

    @AfterEach
    void putStateBack() {
        acup.gunfeel.guard.GuardSettings.fix(null);
        Collections.reverse(restore);
        restore.forEach(Runnable::run);
        Old.SHOOTER.remove();
        Old.POSES.clear();Old.VIEWS.clear();Old.LIMITS.clear();Old.STAND.clear();
        Old.standOldVelocity=false;
        for(var store:stores)((ThreadLocal<?>)field(store,"SHOOTER")).remove();
        stores.clear();
        feature=true;logging=false;worldLogging=false;
        trace.clear();
    }

    private void keepField(Class<?> type,String name) throws Exception {
        var f=type.getDeclaredField(name);f.setAccessible(true);var value=f.get(null);
        restore.add(()->{try {f.set(null,value);}catch(Exception e){throw new AssertionError(e);}});
    }
    private void keepMap(Class<?> type,String name) throws Exception {
        var f=type.getDeclaredField(name);f.setAccessible(true);
        Map map=(Map)f.get(null);var copy=new LinkedHashMap(map);
        restore.add(()->{map.clear();map.putAll(copy);});
    }

    static void flags(boolean on,boolean suits,boolean helmet,boolean worn) {
        ServerSettings.useRemote(new ServerSettings.Snapshot("",Map.of(
                "modelHitboxes",String.valueOf(on),"modelHitboxesSuits",String.valueOf(suits),
                "modelHitboxesHelmet",String.valueOf(helmet),"modelHitboxesWorn",String.valueOf(worn)),Map.of(),""));
    }

    // The banks are unmodifiable: the marked mob's binding goes where resolve keeps the ones it found (CACHE, put back
    // afterwards).
    static void profile(String key) {
        try {
            var cache=(Map<Object,Object>)field(ModelHeads.class,"CACHE");
            cache.clear();
            var layout=ModelHeads.class.getDeclaredMethod("layout",List.class);layout.setAccessible(true);
            Class<?> keys=null,definitions=null;
            for(var c:ModelHeads.class.getDeclaredClasses()) {
                if(c.getSimpleName().equals("Key")) keys=c;
                if(c.getSimpleName().equals("Definition")) definitions=c;
            }
            var makeKey=keys.getDeclaredConstructor(String.class,long.class);makeKey.setAccessible(true);
            var make=definitions.getDeclaredConstructor(HeadProfiles.Binding.class,String.class,float.class);make.setAccessible(true);
            var head=List.of(new HeadProfiles.Zone(1,1,List.of(new HeadZone.Plane(0,1,0,0)),0));
            var limbs=List.of(new HeadProfiles.Zone(2,1,List.of(),0),new HeadProfiles.Zone(3,1,List.of(),0),
                    new HeadProfiles.Zone(4,1,List.of(),0),new HeadProfiles.Zone(5,1,List.of(),0));
            long shape=(long)layout.invoke(null,boxes());
            cache.put(makeKey.newInstance("head:"+key,shape),make.newInstance(new HeadProfiles.Binding(head,0,"marked"),"dataset",1F));
            cache.put(makeKey.newInstance("limbs:"+key,shape),make.newInstance(new HeadProfiles.Binding(limbs,0,"marked"),"dataset",1F));
        } catch(ReflectiveOperationException e) {throw new AssertionError(e);}
    }

    static final class Vec3 {
        static final Vec3 ZERO=new Vec3(0.0,0.0,0.0);
        final double x,y,z;
        Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
        Vec3 add(double x,double y,double z){return new Vec3(this.x+x,this.y+y,this.z+z);}
        Vec3 add(Vec3 p){return add(p.x,p.y,p.z);}
        Vec3 subtract(double x,double y,double z){return add(-x,-y,-z);}
        Vec3 subtract(Vec3 p){return subtract(p.x,p.y,p.z);}
        Vec3 scale(double n){return new Vec3(x*n,y*n,z*n);}
        double lengthSqr(){return x*x+y*y+z*z;}
        double distanceToSqr(Vec3 p){return distanceToSqr(p.x,p.y,p.z);}
        double distanceToSqr(double x,double y,double z){
            double dx=x-this.x,dy=y-this.y,dz=z-this.z;return dx*dx+dy*dy+dz*dz;
        }
        double distanceTo(Vec3 p){double dx=p.x-x,dy=p.y-y,dz=p.z-z;return Math.sqrt(dx*dx+dy*dy+dz*dz);}
        Vec3 normalize(){double d=Math.sqrt(x*x+y*y+z*z);return d<1.0E-5F?ZERO:new Vec3(x/d,y/d,z/d);}
        Vec3 lerp(Vec3 p,double n){return new Vec3(x+n*(p.x-x),y+n*(p.y-y),z+n*(p.z-z));}
        @Override public boolean equals(Object o){return o instanceof Vec3 p && Double.compare(x,p.x)==0 && Double.compare(y,p.y)==0 && Double.compare(z,p.z)==0;}
        @Override public int hashCode(){return Objects.hash(x,y,z);}
        @Override public String toString(){return "("+x+", "+y+", "+z+")";}
    }
    static final class Vecs {
        static Vec3d of(Vec3 p){return new Vec3d(p.x,p.y,p.z);}
        static Vec3 mc(Vec3d p){return new Vec3(p.x(),p.y(),p.z());}
        static Vec3 point(ModelBox b,double x,double y,double z){return mc(ModelContours.point(b,x,y,z));}
    }
    static final class AABB {
        final double minX,minY,minZ,maxX,maxY,maxZ;
        AABB(double x,double y,double z,double xx,double yy,double zz){minX=x;minY=y;minZ=z;maxX=xx;maxY=yy;maxZ=zz;}
        double getXsize(){return maxX-minX;}double getYsize(){return maxY-minY;}double getZsize(){return maxZ-minZ;}
        AABB move(Vec3 p){return move(p.x,p.y,p.z);}
        AABB move(double x,double y,double z){return new AABB(minX+x,minY+y,minZ+z,maxX+x,maxY+y,maxZ+z);}
        AABB inflate(double n){return new AABB(minX-n,minY-n,minZ-n,maxX+n,maxY+n,maxZ+n);}
        boolean intersects(AABB a){return minX<a.maxX && maxX>a.minX && minY<a.maxY && maxY>a.minY && minZ<a.maxZ && maxZ>a.minZ;}
        boolean contains(Vec3 p){return p.x>=minX && p.x<maxX && p.y>=minY && p.y<maxY && p.z>=minZ && p.z<maxZ;}
        Optional<Vec3> clip(Vec3 from,Vec3 to){
            trace.add("aabb_clip");
            double t=new ModelBox("fallback",minX,minY,minZ,getXsize(),0,0,0,getYsize(),0,0,0,getZsize())
                    .clip(from.x,from.y,from.z,to.x,to.y,to.z);
            return t<0?Optional.empty():Optional.of(from.lerp(to,t));
        }
    }
    enum Pose { STANDING, CROUCHING, SWIMMING }
    static final class Level {
        final int number;boolean client;long tick;
        final Map<Integer,Entity> entities=new HashMap<>();
        Level(int number){this.number=number;}
        long getGameTime(){return tick;}boolean isClientSide(){return client;}
        Entity getEntity(int id){return entities.get(id);}
        <T extends Entity> T add(T e,int id){e.level=this;e.id=id;e.uuid=new UUID(number,id);entities.put(id,e);return e;}
    }
    static class Entity {
        Level level;int id,tickCount;UUID uuid;Vec3 position=Vec3.ZERO,velocity=Vec3.ZERO;
        double xo,yo,zo;float yRot,yRotO,width=.6F,height=1.8F;
        boolean alive=true;Pose pose=Pose.STANDING;
        Key type=new Key("test","unknown");
        Entity parent;Entity[] parts=new Entity[0];AABB region;
        Level level(){return level;}int getId(){return id;}UUID getUUID(){return uuid;}boolean isAlive(){return alive;}
        Vec3 position(){return position;}Vec3 getDeltaMovement(){return velocity;}
        float getYRot(){return yRot;}Pose getPose(){return pose;}
        float getBbWidth(){return width;}float getBbHeight(){return height;}Key getType(){return type;}
        double distanceToSqr(Entity e){return position.distanceToSqr(e.position);}
        AABB getBoundingBox(){return region==null?new AABB(-width/2.0,0,-width/2.0,width/2.0,height,width/2.0).move(position):region;}
    }
    static class LivingEntity extends Entity {
        float yBodyRot,eyeHeight=1.62F;boolean drop,hideWool,eligible=true;
        final Map<EquipmentSlot,Stack> equipment=new EnumMap<>(EquipmentSlot.class);
        Stack getItemBySlot(EquipmentSlot slot){return equipment.getOrDefault(slot,Stack.EMPTY);}
        float getEyeHeight(){return eyeHeight;}
    }
    static final class ServerPlayer extends LivingEntity {}
    static final class Sheep extends LivingEntity {boolean sheared;boolean isSheared(){return sheared;}}
    static final class EnderDragon extends LivingEntity {EnderDragonPart[] children;EnderDragonPart[] getSubEntities(){return children;}}
    static final class EnderDragonPart extends Entity {EnderDragon parentMob;}
    static class EntityWormBaseNT extends LivingEntity {}
    static final class EntityPlasticBag extends LivingEntity {}
    static final class EntityFBIDrone extends LivingEntity {}
    static final class EntityUFO extends LivingEntity {}
    static final class EntityHunterChopper extends LivingEntity {}

    enum EquipmentSlot {HEAD,CHEST,LEGS,FEET,BODY,SADDLE}
    record Key(String namespace,String path) {
        String getNamespace(){return namespace;}String getPath(){return path;}
        @Override public String toString(){return namespace+":"+path;}
    }
    static class Item {final Key key;Item(String namespace,String name){key=new Key(namespace,name);}}
    static class Block {}
    static class AbstractSkullBlock extends Block {
        final SkullBlock.Types type;AbstractSkullBlock(SkullBlock.Types type){this.type=type;}
        SkullBlock.Types getType(){return type;}
    }
    static final class SkullBlock {enum Types {DRAGON,SKELETON}}
    static final class BlockItem extends Item {
        final Block block;BlockItem(Block block){super("minecraft","block");this.block=block;}Block getBlock(){return block;}
    }
    record Equippable(EquipmentSlot slot) {}
    static final class Component<T> {}
    static final class DataComponents {
        static final Component<Object> GLIDER=new Component<>();
        static final Component<Equippable> EQUIPPABLE=new Component<>();
    }
    static final class Stack {
        static final Item AIR=new Item("minecraft","air");
        static final Stack EMPTY=new Stack(AIR,null,false,true);
        final Item item;final Equippable equippable;final boolean glider,empty;
        Stack(Item item,EquipmentSlot slot,boolean glider,boolean empty){this.item=item;equippable=slot==null?null:new Equippable(slot);this.glider=glider;this.empty=empty;}
        boolean isEmpty(){return empty;}boolean has(Component<?> key){return key==DataComponents.GLIDER && glider;}
        Item getItem(){return item;}
        <T> T get(Component<T> key){return (T)(key==DataComponents.EQUIPPABLE?equippable:null);}
    }
    static final class BuiltInRegistries {
        static final Registry ENTITY_TYPE=new Registry(),ITEM=new Registry();
        static final class Registry {Key getKey(Object o){return o instanceof Item item?item.key:(Key)o;}}
    }
    static final class Mth {
        static float rotLerp(float t,float a,float b){
            float d=(b-a)%360.0F;if(d>=180.0F)d-=360.0F;if(d< -180.0F)d+=360.0F;return a+t*d;
        }
    }
    static final class Feature {
        static final Feature MODEL_HITBOXES=new Feature();
        boolean on(){trace.add("enabled");return feature;}
    }
    record ModelPosePayload(int entity,UUID uuid,double x,double y,double z,float yaw,List<ModelBox> boxes) {
        static final int MAX_BOXES=128;
        ModelPosePayload {boxes=List.copyOf(boxes);}
    }
    static final class ModelPartEntities {
        static Entity parent(Entity e){return e instanceof LivingEntity?null:e.parent;}
        static Entity[] parts(Entity e){trace.add("parts:"+e.id);return e.parts;}
    }
    static final class ModelHeadKeys {static String key(Entity e){return e.type.toString();}}
    static final class ModelWool {
        static boolean visible(Entity e,ModelBox b){
            trace.add("wool:"+e.id+":"+b.part());
            return !(e instanceof LivingEntity l && l.hideWool && b.part().contains("wool"));
        }
    }
    static final class LimbPolicy {static boolean eligible(Key type){return !type.path().equals("no_limbs");}}
    static final class AvatarHitPolicy {
        static List<ModelBox> filter(LivingEntity e,List<ModelBox> boxes){trace.add("avatar:"+e.id);return e.drop?List.of():boxes;}
    }
    static final class PlaneHitPolicy {
        static List<ModelBox> filter(LivingEntity e,List<ModelBox> boxes){trace.add("plane:"+e.id);return boxes;}
    }
    static final class MobSmoke {
        static void accepted(LivingEntity e,float yaw,List<ModelBox> boxes){trace.add("accepted:"+e.id+":"+yaw+":"+bits(boxes));}
    }
    static final class ModelHitLog {
        static void count(String side,String stage){trace.add(side+"/"+stage);}
        static void event(String side,String stage,Entity e,Supplier<String> details){
            count(side,stage);if(logging)trace.add("detail:"+details.get());
        }
    }
    static final class WorldLog {
        static boolean on(Level l){trace.add("world_on:"+l.number);return worldLogging;}
        static void at(Level l,int unused,String kind,Object... pairs){trace.add(kind+":"+Arrays.toString(pairs));}
    }
    static final class MobBenchMetrics {
        static final boolean ENABLED=false;static int mode=-1;
        static final java.util.concurrent.atomic.LongAdder server=new java.util.concurrent.atomic.LongAdder();
        static long start(){return 0;}
    }
    static final class DragonModelParts {
        static boolean belongs(EnderDragon dragon,EnderDragonPart part,ModelBox box,Vec3 center) {
            trace.add("dragon:"+part.id+":"+bits(center));
            var parts=dragon.getSubEntities();
            String name=box.part(); int index=2;
            if(name.startsWith("root/head")) index=0;
            else if(name.startsWith("root/neck")) index=1;
            else if(name.startsWith("root/tail")) {
                String number=name.substring(9).split("/",2)[0];
                try { index=3+Math.min(2,Integer.parseInt(number)/4); } catch(NumberFormatException ignored) {}
            } else if(name.contains("wing")) index=center.distanceToSqr(parts[6].position())<=center.distanceToSqr(parts[7].position())?6:7;
            return part==parts[index];
        }
    }

static final class Old {
    public static final int RANGE = 96, MAX_UPDATES = 16, INTERVAL = 2, MAX_SYNC_AGE = 5;
    private record PoseAt(UUID entity, Vec3 position, float yaw, float bodyYaw, float yRot, int age, Pose pose, float width, float height, long tick, List<ModelBox> boxes, List<Object> gear) {}
    private static final Map<Level, Map<Integer, PoseAt>> POSES = new WeakHashMap<>();
    private static final Map<ServerPlayer, long[]> LIMITS = new WeakHashMap<>();
    private record ViewAt(PoseAt pose,Vec3 rendered,Vec3 velocity,Level level) {}
    private static final Map<ServerPlayer,Map<Integer,ViewAt>> VIEWS=new WeakHashMap<>();
    private record Contact(Vec3 point,Vec3 origin,double time) {}
    public static final class ShotContext {
        private final ServerPlayer player;
        private final double travel;
        private final Map<UUID,List<Contact>> contacts=new HashMap<>();
        private ShotContext(ServerPlayer player,double travel){this.player=player;this.travel=travel;}
    }
    private static final ThreadLocal<ShotContext> SHOOTER=new ThreadLocal<>();

    public static ShotContext beginShot(Entity owner) {return beginProjectile(owner,0);}
    public static ShotContext beginProjectile(Entity owner,double travel) {
        var previous=SHOOTER.get();
        if(owner instanceof ServerPlayer player)SHOOTER.set(new ShotContext(player,travel));else SHOOTER.remove();
        return previous;
    }
    public static void endShot(ShotContext previous){if(previous==null)SHOOTER.remove();else SHOOTER.set(previous);}

    /** the stand: ticks since the server's pose of {@code target} was caught, -1 for none */
    static synchronized long poseAge(Entity target) {
        var poses=POSES.get(target.level());var p=poses==null?null:poses.get(target.getId());
        return p==null?-1:target.level().getGameTime()-p.tick();
    }

    /** the stand: where a shot of the running shooter finds the mob's model (its place moved on from the shooter's view) */
    static synchronized Vec3 standOrigin(Entity target) {
        return origin(target);
    }

    /** the stand (BlastStand's hits): the mob's way on from a pose as it was before (a grounded mob's gravity, an old way kept) */
    static volatile boolean standOldVelocity;

    /**
     * the mob's last step, the way it goes on: none standing (its stored motion holds the game's leftover gravity), the
     * whole step walking (the stored one is after the ground's friction), its rise or fall in the air, its mount's way
     * riding; a jump of more than two blocks is a teleport, no way on
     */
    static Vec3 moving(Entity target) {
        var step=target.position().subtract(target.xo,target.yo,target.zo);
        return step.lengthSqr()>4?Vec3.ZERO:step;
    }

    private static ViewAt view(Entity target) {
        var context=SHOOTER.get();ServerPlayer player=context==null?null:context.player;
        var views=player==null?null:VIEWS.get(player);
        var view=views==null?null:views.get(target.getId());
        return view!=null && player.level()==target.level() && view.level()==target.level() && compatible(target,view.pose())
                && target.level().getGameTime()-view.pose().tick()<=MAX_SYNC_AGE?view:null;
    }
    private static PoseAt pose(Entity target,Map<Integer,PoseAt> poses) {
        var view=view(target);
        return view==null?(poses==null?null:poses.get(target.getId())):view.pose();
    }
    private static Vec3 origin(Entity target) {
        var view=view(target);
        // Отсчитываем движение от времени снимка, а не от порядка обхода сущностей.
        return view==null?target.position():view.rendered().add(view.velocity().scale(target.level().getGameTime()-view.pose().tick()));
    }
    private static Vec3 impactOrigin(Entity target,Vec3 point){
        var contact=contact(target,point);
        return contact==null?origin(target):contact.origin();
    }
    public static double contactTime(Entity target,Vec3 point){
        var contact=contact(target,point);return contact==null?Double.NaN:contact.time();
    }
    private static Contact contact(Entity target,Vec3 point){
        var parent=ModelPartEntities.parent(target);if(parent!=null)target=parent;
        var context=SHOOTER.get();var contacts=context==null?null:context.contacts.get(target.getUUID());
        if(contacts!=null)for(int i=contacts.size()-1;i>=0;i--)if(contacts.get(i).point().distanceToSqr(point)<1e-10)return contacts.get(i);
        return null;
    }
    private static double angle(LivingEntity target,PoseAt pose) {
        return view(target)!=null?0:turnAngle(target,pose);
    }

    private Old() {}

    // What the target wears, on its hitbox (WornGear): on unless the server turns modelHitboxesWorn off. Armor: an
    // equippable for its slot, vanilla's (HumanoidArmorLayer) or a mod's that draws its own model (NTM's suits); not a
    // glider (the elytra) or a block. On the head a skull or another block as CustomHeadLayer draws it.
    static WornGear.Worn worn(Entity target) {
        if(!(target instanceof LivingEntity living) || !ReaimTimes.flag("modelHitboxesWorn",true)) return WornGear.Worn.NOTHING;
        return new WornGear.Worn(wornHead(living),armor(living,EquipmentSlot.CHEST),
                armor(living,EquipmentSlot.LEGS),armor(living,EquipmentSlot.FEET));
    }
    private static boolean armor(LivingEntity living,EquipmentSlot slot) {
        var stack=living.getItemBySlot(slot);
        if(stack.isEmpty() || stack.has(DataComponents.GLIDER)
                || stack.getItem() instanceof BlockItem) return false;
        var equippable=stack.get(DataComponents.EQUIPPABLE);
        return equippable!=null && equippable.slot()==slot;
    }
    private static WornGear.Head wornHead(LivingEntity living) {
        var stack=living.getItemBySlot(EquipmentSlot.HEAD);
        if(stack.isEmpty()) return WornGear.Head.NONE;
        if(armor(living,EquipmentSlot.HEAD)) return WornGear.Head.ARMOR;
        if(stack.getItem() instanceof BlockItem block)
            return !(block.getBlock() instanceof AbstractSkullBlock skull)?WornGear.Head.BLOCK
                    :skull.getType()==SkullBlock.Types.DRAGON?WornGear.Head.DRAGON:WornGear.Head.SKULL;
        return WornGear.Head.NONE;
    }
    // The hitbox of what is worn. Armor is caught as it is drawn, as geometry of its layer: Flywheel's armor draws
    // (".../armor/slots/<n>/draws/<n>/...") and, without Flywheel, the layer's model (MixinEquipmentLayerModel,
    // NtmMeshHits.ARMOR_SUFFIX); NTM's suits as their own meshes. That drawn armor is the hitbox: open where its
    // texture is clear (a helmet's face, a chestplate's forearms), leggings 0.4 and boots 0.9 pixels off the leg.
    // The parts under it do not grow as well, or the hitbox stands off the armor up to a pixel all round. A skull, a
    // dragon head or a block on the head grows the head (WornGear) unless it is caught as well: Flywheel draws it as
    // a layer (".../wornHead/draws/..."); without Flywheel, and a block always, it is not caught. The head and limb
    // zones grow with all of it (wornZones): a shot on a helmet is a shot in the head.
    private static List<ModelBox> wornBoxes(Entity target,PoseAt p) {
        if(bodyOnly(target)) return p.boxes();
        return WornGear.boxes(p.boxes(),drawn(worn(target),p.boxes()));
    }
    // The mob AI's bots (NTM's FBI agent and test dummy, the model of ten parts): hit where the body and the armour are
    // drawn, what they wear growing no box (an agent's glass block on the head made its head 10 px instead of 8). A
    // shot on a piece of armour is a shot in the part under it (armourZone): a helmet the head, a sleeve, a legging or
    // a boot the limb, a chestplate the body. The head and limb zones grown by the armour (not by a block or a skull on
    // the head) are for armour not caught as a layer's draw: grown, the zones of neighbouring parts overlap a pixel or
    // two (a chestplate's lower edge in the thigh's), where the piece hit tells them apart.
    static boolean bodyOnly(Entity target) {
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        return "hbm".equals(id.getNamespace()) && ("entity_fbi".equals(id.getPath()) || "entity_test_dummy".equals(id.getPath()));
    }

    // zones ModelHeads found on the bare model, grown with what is worn
    private static List<HeadZone> wornZones(Entity target,PoseAt p,List<HeadZone> zones) {
        var worn=worn(target);
        if(bodyOnly(target)) {
            // the armour caught as its draws: armourZone tells a shot on it; the bare parts' zones stay their own
            for(var b:p.boxes()) if(armourPiece(b.part())) return zones;
            worn=armour(worn);
        } else if(worn.any() && layered(target,p.boxes())) {
            // the same for every other humanoid and a player: the pieces caught grow nothing (a skull or a block on the
            // head, or a helmet drawn otherwise, still grows the head)
            worn=unarmoured(worn,p.boxes());
        }
        if(suitsOn() && worn.any() && target instanceof LivingEntity living) worn=unsuited(worn,ntmWorn(living),p.boxes());
        return worn.any()?WornGear.zones(zones,worn,WornGear.humanoid(p.boxes()),WornGear.split(p.boxes())):zones;
    }

    // the game's points into core's (ModelHitZones): a shot in the model's frame
    static Zone armourZone(List<ModelBox> boxes,Vec3 local) {
        return ModelHitZones.armourZone(boxes,local.x,local.y,local.z);
    }

    static ModelBox partAt(List<ModelBox> boxes,Vec3 local) {
        return ModelHitZones.partAt(boxes,local.x,local.y,local.z);
    }

    private static final EquipmentSlot[] SUIT_SLOTS={EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};

    /**
     * which slots hold an NTM piece (a suit's group counts only under its piece: an NTM mob's own model may have a
     * "Head"); one shared array of falses when none does
     */
    static boolean[] ntmWorn(LivingEntity target) {
        boolean[] out=null;
        for(int i=0;i<4;i++) {
            var stack=target.getItemBySlot(SUIT_SLOTS[i]);
            if(stack.isEmpty()) continue;
            var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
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
        return bodyOnly(target) || suitsOn() && WornGear.humanoid(boxes);
    }
    public static boolean enabled() {
        return (!MobBenchMetrics.ENABLED || MobBenchMetrics.mode!=0)
                && Feature.MODEL_HITBOXES.on() && ReaimTimes.flag("modelHitboxes", true);
    }

    public static synchronized void receive(ServerPlayer observer, ModelPosePayload p) {
        long started=MobBenchMetrics.start();
        try { receiveTimed(observer,p); }
        finally { if(MobBenchMetrics.ENABLED) MobBenchMetrics.server.add(System.nanoTime()-started); }
    }

    private static void receiveTimed(ServerPlayer observer, ModelPosePayload p) {
        ModelHitLog.count("server", "packet_received");
        if (!enabled()) {
            ModelHitLog.event("server", "disabled", observer, () -> "packet_entity=" + p.entity());
            return;
        }
        long tick = observer.level().getGameTime();
        long[] rate = LIMITS.computeIfAbsent(observer, k -> new long[] {tick / INTERVAL, 0});
        if (rate[0] != tick / INTERVAL) { rate[0] = tick / INTERVAL; rate[1] = 0; }
        if (++rate[1] > MAX_UPDATES * 2) {
            ModelHitLog.event("server", "rate_rejected", observer, () -> "packets=" + rate[1] + " tick=" + tick);
            return;
        }
        Entity target = observer.level().getEntity(p.entity());
        if (!(target instanceof LivingEntity living) || !target.isAlive() || !target.getUUID().equals(p.uuid())
                || observer.distanceToSqr(target) > RANGE * RANGE || !Double.isFinite(p.x()) || !Double.isFinite(p.y())
                || !Double.isFinite(p.z()) || !Float.isFinite(p.yaw()) || target.position().distanceToSqr(new Vec3(p.x(), p.y(), p.z())) > 16
                || p.boxes().isEmpty() || p.boxes().size() > ModelPosePayload.MAX_BOXES) {
            ModelHitLog.event("server", "target_rejected", target, () -> "observer=" + observer.getId()
                    + " packet_entity=" + p.entity() + " packet_uuid=" + p.uuid()
                    + " target_uuid=" + (target == null ? null : target.getUUID())
                    + " alive=" + (target != null && target.isAlive())
                    + " distance2=" + (target == null ? -1 : observer.distanceToSqr(target))
                    + " packet_pos=" + p.x() + "," + p.y() + "," + p.z()
                    + " target_pos=" + (target == null ? null : target.position()) + " yaw=" + p.yaw() + " cubes=" + p.boxes().size());
            return;
        }
        double radius = radius(target);
        if (p.boxes().stream().anyMatch(b -> !b.valid(radius))) {
            ModelHitLog.event("server", "geometry_rejected", target, () -> "radius=" + radius + " invalid_cube="
                    + p.boxes().stream().filter(b -> !b.valid(radius)).findFirst().orElse(null));
            return;
        }
        var filtered=PlaneHitPolicy.filter(living,AvatarHitPolicy.filter(living,p.boxes()));
        if(filtered.isEmpty()) return;
        put(observer.level(), living, p.yaw(), filtered);
        var saved=POSES.get(observer.level()).get(target.getId());
        var views=VIEWS.computeIfAbsent(observer,k->new HashMap<>());
        var previous=views.get(target.getId());var rendered=new Vec3(p.x(),p.y(),p.z());
        // how the mob moves on from the pose: from the last two poses when they are close, else its last step. Its stored
        // motion (as before) holds a standing mob's leftover gravity (-0.0784 a tick): kept between a crowd's poses, the
        // model sank up to 0.4 block in the 5 ticks a view lasts, and shots went over a standing bot's head
        var velocity=standOldVelocity?target.getDeltaMovement():moving(target);
        if(previous!=null && compatible(target,previous.pose())) {
            long elapsed=tick-previous.pose().tick();
            if(elapsed>0 && elapsed<=MAX_SYNC_AGE) velocity=rendered.subtract(previous.rendered()).scale(1.0/elapsed);
            else if(standOldVelocity) velocity=previous.velocity();
        }
        views.put(target.getId(),new ViewAt(saved,rendered,velocity,observer.level()));
        MobSmoke.accepted(living, p.yaw(), filtered.stream().filter(b -> ModelWool.visible(living,b)).toList());
        ModelHitLog.event("server", "accepted", living, () -> "observer=" + observer.getId() + " cubes=" + p.boxes().size()
                + " tick=" + tick + " rendered=" + p.x() + "," + p.y() + "," + p.z()
                + " authority=" + living.position() + " first_cube=" + p.boxes().getFirst());
    }

    public static double radius(Entity target) {
        // Also bounds candidate lookup: no accepted cube extends beyond this distance from the entity origin.
        return Math.min(256, Math.max(16, Math.max(target.getBbWidth(), target.getBbHeight()) * 4));
    }

    public static synchronized void put(Level level, LivingEntity target, float yaw, List<ModelBox> boxes) {
        putAt(level, target, yaw, boxes, level.getGameTime());
    }

    // Явная отметка захвата также позволяет воспроизвести пропуск кадров в серверном стенде.
    static synchronized void putAt(Level level, LivingEntity target, float yaw, List<ModelBox> boxes, long tick) {
        Map<Integer, PoseAt> poses = POSES.computeIfAbsent(level, k -> new HashMap<>());
        poses.put(target.getId(), new PoseAt(target.getUUID(), target.position(), yaw, target.yBodyRot, target.getYRot(), target.tickCount, target.getPose(),
                target.getBbWidth(), target.getBbHeight(), tick, List.copyOf(boxes), gear(target)));
    }

    // Пропуск рендера не меняет модель сущности. Следим за корнем раз в игровой тик,
    // не запуская рендерер или анимацию, и удаляем только действительно несовместимые позы.
    public static synchronized void tick(Level level) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        if (poses == null) return;
        if (!enabled()) { clear(level); return; }
        var it = poses.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            PoseAt p = entry.getValue();
            Entity target = level.getEntity(entry.getKey());
            if (!compatible(target, p)) {
                it.remove();
            } else if (!target.position().equals(p.position())) {
                entry.setValue(new PoseAt(p.entity(), target.position(), p.yaw(), p.bodyYaw(), p.yRot(), p.age(), p.pose(),
                        p.width(), p.height(), p.tick(), p.boxes(), p.gear()));
            }
        }
        for(var observer:VIEWS.entrySet()) {
            observer.getValue().entrySet().removeIf(entry->{
                var v=entry.getValue();
                if(v.level()!=level)return false;
                var target=level.getEntity(entry.getKey());
                if(observer.getKey().level()!=level || !compatible(target,v.pose())
                        || level.getGameTime()-v.pose().tick()>MAX_SYNC_AGE)return true;
                var p=v.pose();
                entry.setValue(new ViewAt(new PoseAt(p.entity(),target.position(),p.yaw(),p.bodyYaw(),p.yRot(),p.age(),p.pose(),
                        p.width(),p.height(),p.tick(),p.boxes(),p.gear()),v.rendered(),v.velocity(),level));
                return false;
            });
        }
    }

    /** the game tick the pose kept for this entity was caught, or Long.MIN_VALUE: none */
    public static synchronized long caught(Level level, Entity target) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        PoseAt p = poses == null ? null : poses.get(target.getId());
        return p == null ? Long.MIN_VALUE : p.tick();
    }

    /** drops the pose kept for this entity if it is the one caught at this tick (a server's own: AiLean) */
    public static synchronized void forget(Level level, Entity target, long tick) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        PoseAt p = poses == null ? null : poses.get(target.getId());
        if (p != null && p.tick() == tick) poses.remove(target.getId());
    }

    public static synchronized void clear(Level level) {
        POSES.remove(level);
        STAND.remove(level);
        VIEWS.values().forEach(views->views.values().removeIf(v->v.level()==level));
    }

    public static synchronized List<Entity> candidates(Level level, Entity except, List<Entity> original, AABB area,
            java.util.function.Predicate<Entity> filter) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        if (poses == null || !enabled()) return original;
        List<Entity> out = new ArrayList<>(original);
        for (var entry : poses.entrySet()) {
            Entity target = level.getEntity(entry.getKey());
            if(!compatible(target,entry.getValue()) || target==except || !target.getBoundingBox().inflate(radius(target)).intersects(area)) continue;
            if(target instanceof EnderDragon dragon)
                for(var part:dragon.getSubEntities()) if(part!=except && filter.test(part) && !out.contains(part)) out.add(part);
            for(var part:ModelPartEntities.parts(target))
                if(part!=null && part!=except && filter.test(part) && !out.contains(part)) out.add(part);
            if(filter.test(target) && !out.contains(target)) out.add(target);
        }
        return out;
    }

    // No data, teleport, changed size/posture: keep the original hitbox. An available model missed by the
    // ray is a real miss, never replaced with a hit on the enclosing entity AABB.
    private static boolean usable(Entity target, PoseAt p) {
        return enabled() && compatible(target, p);
    }

    private static boolean compatible(Entity target, PoseAt p) {
        return target != null && target.isAlive() && p != null && p.entity().equals(target.getUUID())
                && target.position().distanceToSqr(p.position()) <= 16 && p.pose() == target.getPose()
                && p.width() == target.getBbWidth() && p.height() == target.getBbHeight() && p.gear().equals(gear(target));
    }

    // what it wore when the pose was caught: the armor layers (a wolf's or horse's body armor and a saddle too) are in
    // the boxes, so a pose outlives no change of them
    private static List<Object> gear(Entity target) {
        if(!(target instanceof LivingEntity living)) return List.of();
        return List.of(living.getItemBySlot(EquipmentSlot.HEAD).getItem(),
                living.getItemBySlot(EquipmentSlot.CHEST).getItem(),
                living.getItemBySlot(EquipmentSlot.LEGS).getItem(),
                living.getItemBySlot(EquipmentSlot.FEET).getItem(),
                living.getItemBySlot(EquipmentSlot.BODY).getItem(),
                living.getItemBySlot(EquipmentSlot.SADDLE).getItem());
    }

    // F3+B получает ровно ту же позу и те же проверки актуальности, что пересечение луча.
    public static synchronized boolean hasPose(Entity target) {
        if(!(target instanceof LivingEntity)) return false;
        var poses=POSES.get(target.level());
        return poses!=null && usable(target,poses.get(target.getId()));
    }
    public static synchronized ModelHeads.Hit head(Entity target,Vec3 point) {
        if(!enabled()) return new ModelHeads.Hit(false,false,"disabled","точные хитбоксы отключены",0);
        var parent=ModelPartEntities.parent(target);Entity root=parent==null?target:parent;
        if(!(root instanceof LivingEntity living) || point==null) return new ModelHeads.Hit(true,false,"unknown","нет живой цели или точки",0);
        String type=ModelHeadKeys.key(root);
        if(ModelHeads.noHead(type)) return new ModelHeads.Hit(true,false,"dataset","размечено без головы",1);
        var poses=POSES.get(root.level());var pose=pose(root,poses);
        if(!usable(root,pose)) return heightHead(living,point);
        var resolved=ModelHeads.resolve(type,pose.boxes(),pose.yaw());
        if(resolved.source().equals("height")) return heightHead(living,point);
        double angle=angle(living,pose);
        var local=unturn(point.subtract(impactOrigin(root,point)),angle);
        var piece=layered(root,pose.boxes())?armourZone(pose.boxes(),local):null;
        if(piece!=null) return new ModelHeads.Hit(true,piece==Zone.HEAD,resolved.source(),"броня: часть под ней",resolved.confidence());
        if((helmetsOn() || suitsOn()) && !resolved.zones().isEmpty()) {
            var on=partAt(pose.boxes(),local);
            if(on!=null) {
                var worn=ntmWorn(living);
                if(helmetsOn() && helmet(worn[0],on.part())) return new ModelHeads.Hit(true,true,resolved.source(),"шлем",resolved.confidence());
                // a suit's piece not on the head: not the head, whatever zone it reaches into
                var suit=suitsOn()?suitPiece(worn,on.part()):null;
                if(suit!=null && suit!=Zone.HEAD) return new ModelHeads.Hit(true,false,resolved.source(),"костюм: часть под ним",resolved.confidence());
            }
        }
        boolean head=HeadZone.contains(wornZones(root,pose,resolved.zones()),local.x,local.y,local.z);
        return new ModelHeads.Hit(true,head,resolved.source(),resolved.reason(),resolved.confidence());
    }
    private static ModelHeads.Hit heightHead(LivingEntity living,Vec3 point) {
        double margin=living.getBbHeight()-living.getEyeHeight();
        return new ModelHeads.Hit(true,living.isAlive() && point.y>impactOrigin(living,point).y+living.getBbHeight()-margin*2,
                "height","высотная зона NTM с прежним допуском",0F);
    }
    static synchronized boolean limb(Entity target,Vec3 point) {
        if(!enabled() || point==null) return false;
        var parent=ModelPartEntities.parent(target);Entity root=parent==null?target:parent;
        if(!(root instanceof LivingEntity living) || !LimbPolicy.eligible(root.getType())) return false;
        var poses=POSES.get(root.level());var pose=pose(root,poses);
        if(!usable(root,pose)) return false;
        double angle=angle(living,pose);
        var local=unturn(point.subtract(impactOrigin(root,point)),angle);
        var piece=layered(root,pose.boxes())?armourZone(pose.boxes(),local):null;
        if(piece!=null) return piece==Zone.LIMB;
        var limbs=ModelHeads.limbs(ModelHeadKeys.key(root),pose.boxes(),pose.yaw()).zones();
        // a suit's piece: the part it covers (a mob with limbs only)
        var worn=suitsOn() && !limbs.isEmpty()?ntmWorn(living):NONE_WORN;
        if(worn!=NONE_WORN) {
            var on=partAt(pose.boxes(),local);
            var suit=on==null?null:suitPiece(worn,on.part());
            if(suit!=null) return suit==Zone.LIMB;
        }
        return HeadZone.contains(wornZones(root,pose,limbs),local.x,local.y,local.z);
    }
    public static synchronized List<HeadZone> headZones(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose) || !(target instanceof LivingEntity living)) return List.of();
        String type=ModelHeadKeys.key(target);
        var resolved=ModelHeads.resolve(type,pose.boxes(),pose.yaw());
        double angle=turnAngle(living,pose);
        var out=new ArrayList<HeadZone>();
        for(var zone:wornZones(target,pose,resolved.zones())) out.add(world(zone,angle,target.position()));
        // a helmet is the head (head()): F3+B shows it as the head, not as the body
        if(helmetsOn() && !resolved.zones().isEmpty()) {
            boolean headWorn=ntmWorn(living)[0];
            for(var b:pose.boxes()) if(helmet(headWorn,b.part())) out.add(world(new HeadZone(b,List.of()),angle,target.position()));
        }
        return List.copyOf(out);
    }
    /** the stand (BotStand): the limb zones in the world, as limb() takes them (grown with what is worn) */
    static synchronized List<HeadZone> standLimbZones(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose) || !(target instanceof LivingEntity living)) return List.of();
        var zones=wornZones(target,pose,ModelHeads.limbs(ModelHeadKeys.key(target),pose.boxes(),pose.yaw()).zones());
        double angle=turnAngle(living,pose);
        var out=new ArrayList<HeadZone>();
        for(var zone:zones) out.add(world(zone,angle,target.position()));
        return List.copyOf(out);
    }
    // Зона в мир: коробка, плоскости и кубы (pieces) — одним поворотом на angle и сдвигом в position.
    static HeadZone world(HeadZone zone,double angle,Vec3 position) {
        double cos=Math.cos(-angle),sin=Math.sin(-angle);var box=zone.box();
        return HeadZone.local(world(box,cos,sin,position),zone.planes().stream().map(p->HeadZone.localPlane(box,p)).toList(),zone.pieces().stream().map(b->world(b,cos,sin,position)).toList());
    }
    private static ModelBox world(ModelBox box,double cos,double sin,Vec3 position) {
        return ModelTurns.world(box,cos,sin,position.x,position.y,position.z);
    }
    // Стенд и взрыв по частям (BlastParts): части позы в мире (без надетого, как worldBoxes) и размечена ли каждая головой и конечностью — сама
    // коробка зоны или куб коробки вокруг кубов части (HeadZone.pieces). По самой коробке, не по имени: у части
    // одного имени размечены бывают не все коробки (camel_husk: root/body/head трижды, зоны у двух).
    record StandPart(ModelBox box,boolean head,boolean limb) {}
    static synchronized List<StandPart> standParts(Entity target) {
        var at=standPose(target);
        if(at==null) return List.of();
        var out=new ArrayList<StandPart>(at.parts().size());
        for(var part:at.parts()) out.add(new StandPart(at.world(part.box()),part.head(),part.limb()));
        return List.copyOf(out);
    }
    // The parts of a mob's pose in the model's frame with their head and limb marks (ModelHeads finds them slowly), kept
    // while its boxes and turn are the same: a client sends a mob's new pose every dozen ticks or so in a crowd, a
    // leaning bot puts the same boxes each tick, the mob moves and turns every tick. memo: what a caller works out of the
    // parts once per pose (BlastParts: which count and their shares).
    static final class StandCache {
        final List<ModelBox> boxes;final float yaw;final boolean sheared;final List<StandPart> parts;
        volatile Object memo;
        StandCache(List<ModelBox> boxes,float yaw,boolean sheared,List<StandPart> parts) {this.boxes=boxes;this.yaw=yaw;this.sheared=sheared;this.parts=parts;}
        boolean same(PoseAt p,boolean sheared) {
            return this.sheared==sheared && Float.compare(yaw,p.yaw())==0 && (boxes==p.boxes() || boxes.equals(p.boxes()));
        }
    }
    // a pose's parts and the turn and place that put them in the world now
    record StandPose(StandCache cache,double cos,double sin,Vec3 position) {
        List<StandPart> parts() {return cache.parts;}
        ModelBox world(ModelBox box) {return Old.world(box,cos,sin,position);}
    }
    private static final Map<Level,Map<Integer,StandCache>> STAND=new WeakHashMap<>();
    static synchronized StandPose standPose(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose) || !(target instanceof LivingEntity living)) return null;
        boolean sheared=!target.level().isClientSide() && target instanceof Sheep sheep && sheep.isSheared();
        var cached=STAND.computeIfAbsent(target.level(),l->new HashMap<>());
        var cache=cached.get(target.getId());
        if(cache==null || !cache.same(pose,sheared)) {
            String type=ModelHeadKeys.key(target);
            var heads=ModelHeads.resolve(type,pose.boxes(),pose.yaw()).zones();
            var limbs=LimbPolicy.eligible(target.getType())?ModelHeads.limbs(type,pose.boxes(),pose.yaw()).zones():List.<HeadZone>of();
            var parts=new ArrayList<StandPart>(pose.boxes().size());
            for(var box:pose.boxes()) {
                if(!target.level().isClientSide() && !ModelWool.visible(target,box)) continue;
                parts.add(new StandPart(box,zoned(heads,box),zoned(limbs,box)));
            }
            // the ids of mobs gone stay behind: let the map go now and then
            if(cached.size()>4096) cached.clear();
            cache=new StandCache(pose.boxes(),pose.yaw(),sheared,List.copyOf(parts));
            cached.put(target.getId(),cache);
        }
        double angle=turnAngle(living,pose);
        return new StandPose(cache,Math.cos(-angle),Math.sin(-angle),target.position());
    }
    private static boolean zoned(List<HeadZone> zones,ModelBox box) {
        for(var zone:zones) if(zone.box().equals(box) || zone.pieces().contains(box)) return true;
        return false;
    }
    public static synchronized ModelHeads.Resolution headResolution(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose)) return new ModelHeads.Resolution(List.of(),"unknown","нет совместимой позы модели",0,0);
        String type=ModelHeadKeys.key(target);
        return ModelHeads.resolve(type,pose.boxes(),pose.yaw());
    }
    public static synchronized List<Vec3d[]> outlines(Entity target) {
        return ModelContours.edges(worldBoxes(target));
    }

    // Стенд: привязка конечностей по той же позе, что у headResolution.
    static synchronized ModelHeads.Resolution limbResolution(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose)) return new ModelHeads.Resolution(List.of(),"unknown","нет совместимой позы модели",0,0);
        return ModelHeads.limbs(ModelHeadKeys.key(target),pose.boxes(),pose.yaw());
    }
    // Стенд: части позы в кадре, где HeadProfiles.bind сравнивает их с разметкой (центр повёрнут на yaw позы),
    // и вершины сетки части в том же кадре.
    record ProfilePart(HeadProfiles.Ref ref,List<Vec3d> vertices) {}
    static synchronized List<ProfilePart> profileParts(Entity target) {
        var poses=POSES.get(target.level());var pose=poses==null?null:poses.get(target.getId());
        if(!usable(target,pose)) return List.of();
        double a=Math.toRadians(pose.yaw()),cos=Math.cos(a),sin=Math.sin(a);
        java.util.function.UnaryOperator<Vec3d> turn=c->new Vec3d(cos*c.x()+sin*c.z(),c.y(),-sin*c.x()+cos*c.z());
        return pose.boxes().stream().map(b->{
            var data=HeadLabelGeometry.triangles(b);var vertices=new java.util.LinkedHashSet<Vec3d>();
            for(int at=0;at<data.length;at+=3) {
                var v=turn.apply(ModelContours.point(b,data[at],data[at+1],data[at+2]));
                vertices.add(new Vec3d(Math.round(v.x()*1e4)/1e4,Math.round(v.y()*1e4)/1e4,Math.round(v.z()*1e4)/1e4));
            }
            return new ProfilePart(new HeadProfiles.Ref(b.part(),HeadProfiles.size(b),HeadProfiles.shape(b),turn.apply(ModelContours.point(b,.5,.5,.5)),-1),List.copyOf(vertices));
        }).toList();
    }
    public static synchronized List<ModelBox> worldBoxes(Entity target) {
        Map<Integer, PoseAt> poses = POSES.get(target.level());
        PoseAt p = poses == null ? null : poses.get(target.getId());
        if (!usable(target, p) || !(target instanceof LivingEntity living)) return List.of();
        double angle = turnAngle(living, p);
        List<ModelBox> out = new ArrayList<>(p.boxes().size());
        double cos=Math.cos(-angle),sin=Math.sin(-angle);
        for (ModelBox box : wornBoxes(target,p)) {
            if(!target.level().isClientSide() && !ModelWool.visible(target,box)) continue;
            out.add(world(box,cos,sin,target.position()));
        }
        return out;
    }

    public static synchronized Optional<Vec3> clip(Entity target, Vec3 from, Vec3 to, AABB fallback) {
        var dragonPart=target instanceof EnderDragonPart part?part:null;
        var parent=ModelPartEntities.parent(target);
        Entity root=dragonPart!=null?dragonPart.parentMob:parent!=null?parent:target;
        Map<Integer, PoseAt> poses = POSES.get(target.level());
        PoseAt p = root==null ? null : pose(root,poses);
        boolean fresh = usable(root, p);
        if (!fresh || !(root instanceof LivingEntity living)) {
            if (!from.equals(to)) ModelHitLog.event(target.level().isClientSide() ? "client" : "server", "clip_fallback", target,
                    () -> "enabled=" + enabled() + " has_pose=" + (p != null) + " age=" + (p == null ? -1 : target.level().getGameTime() - p.tick())
                            + " uuid_matches=" + (p != null && p.entity().equals(target.getUUID()))
                            + " stored_pose=" + (p == null ? null : p.pose()) + " current_pose=" + target.getPose()
                            + " stored_size=" + (p == null ? "none" : p.width() + "," + p.height())
                            + " current_size=" + target.getBbWidth() + "," + target.getBbHeight()
                            + " displacement2=" + (p == null ? -1 : target.position().distanceToSqr(p.position()))
                            + " from=" + from + " to=" + to);
            return fallback.contains(from) ? Optional.of(from) : fallback.clip(from, to);
        }
        Vec3 segmentFrom=from,segmentTo=to;
        if(parent!=null && dragonPart==null) {
            // Не расширяем область части на 0.3 вместе с AABB снаряда.
            // Часть сохраняет свой урон, но её невидимая коробка сама по себе
            // больше не является поверхностью попадания.
            AABB region=target.getBoundingBox().move(origin(root).subtract(root.position()));
            if(region.getXsize()<=0 || region.getYsize()<=0 || region.getZsize()<=0) return Optional.empty();
            var carrier=new ModelBox("part_region",region.minX,region.minY,region.minZ,
                    region.getXsize(),0,0,0,region.getYsize(),0,0,0,region.getZsize());
            double[] span=carrier.carrierSpan(from.x,from.y,from.z,to.x,to.y,to.z);
            if(span==null) return Optional.empty();
            segmentFrom=from.lerp(to,span[0]); segmentTo=from.lerp(to,span[1]);
        }
        double angle = angle(living,p);
        Vec3 rootOrigin=origin(root);
        var context=SHOOTER.get();var view=view(root);
        double duration=context==null || context.travel<=0 || from.equals(to)?0:Math.min(1,from.distanceTo(to)/context.travel);
        Vec3 motion=view==null?Vec3.ZERO:view.velocity().scale(duration);
        double length=from.distanceTo(to);
        double first=length<=1e-12?0:from.distanceTo(segmentFrom)/length,last=length<=1e-12?0:from.distanceTo(segmentTo)/length;
        Vec3 a = unturn(segmentFrom.subtract(rootOrigin.add(motion.scale(first))), angle),
                b = unturn(segmentTo.subtract(rootOrigin.add(motion.scale(last))), angle);
        double nearest = Double.POSITIVE_INFINITY;
        String part = "";
        for (ModelBox box : wornBoxes(root,p)) {
            if(!target.level().isClientSide() && !ModelWool.visible(root,box)) continue;
            if(dragonPart!=null) {
                var center=unturn(Vecs.point(box,.5,.5,.5),-angle).add(root.position());
                if(!DragonModelParts.belongs(dragonPart.parentMob,dragonPart,box,center)) continue;
            }
            double t = box.clip(a.x, a.y, a.z, b.x, b.y, b.z);
            if (t >= 0 && t < nearest) { nearest = t; part = box.part(); }
        }
        if (!from.equals(to)) {
            final double at = nearest;
            final String name = part;
            ModelHitLog.event(target.level().isClientSide() ? "client" : "server", "clip_model", target,
                    () -> "result=" + (Double.isFinite(at) ? "hit" : "miss") + " part=" + name + " t=" + at
                            + " cubes=" + p.boxes().size() + " age=" + (target.level().getGameTime() - p.tick())
                            + " shooter=" + (SHOOTER.get()==null?"none":SHOOTER.get().player.getId())
                            + " origin=" + rootOrigin + " authority=" + root.position()
                            + " from=" + from + " to=" + to);
        }
        if (WorldLog.on(target.level()) && !from.equals(to)) WorldLog.at(target.level(), -1, "model_hit", "target", target.getId(),
                "part", part, "result", Double.isFinite(nearest) ? "hit" : "miss", "age", target.level().getGameTime() - p.tick());
        if(!Double.isFinite(nearest))return Optional.empty();
        Vec3 point=segmentFrom.lerp(segmentTo,nearest);
        if(context!=null){
            double time=first+(last-first)*nearest;
            var contacts=context.contacts.computeIfAbsent(root.getUUID(),k->new ArrayList<>());
            if(contacts.size()<32)contacts.add(new Contact(point,rootOrigin.add(motion.scale(time)),duration*time));
        }
        return Optional.of(point);
    }

    // how a mob's renderer turns it: ModelTurns.Turn; core's turnAngle and the game's fields for it
    private static final ClassValue<Turn> TURNS=new ClassValue<>() {
        @Override protected Turn computeValue(Class<?> type) { return turn(type); }
    };
    static Turn turn(Class<?> type) {
        if(EntityWormBaseNT.class.isAssignableFrom(type)) return Turn.WORM;
        if(EntityPlasticBag.class.isAssignableFrom(type)) return Turn.YAW_BACK;
        if(EntityFBIDrone.class.isAssignableFrom(type)) return Turn.FIXED;
        if(EntityUFO.class.isAssignableFrom(type)) return Turn.SPIN;
        if(EntityHunterChopper.class.isAssignableFrom(type)) return Turn.YAW;
        return Turn.BODY;
    }
    // How far the drawn model has turned since the pose was caught, in the body's terms.
    static double turnAngle(LivingEntity target, PoseAt p) {
        return turnAngle(target, p.yaw(), p.bodyYaw(), p.yRot(), p.age());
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

    private static Vec3 unturn(Vec3 p, double angle) {
        return unturn(p, Math.cos(angle), Math.sin(angle));
    }
    // Для многих частей одной позы cos и sin считаются один раз.
    private static Vec3 unturn(Vec3 p, double cos, double sin) {
        return new Vec3(ModelTurns.unturnX(p.x, p.z, cos, sin), p.y, ModelTurns.unturnZ(p.x, p.z, cos, sin));
    }
}

    static class Fresh extends ModelHitsBase<Level,Entity,ServerPlayer> {
        Fresh() {stores.add(this);}
        @Override protected ServerPlayer player(Entity owner) {return owner instanceof ServerPlayer player?player:null;}
        @Override protected ModelHitsBase.ShotContext<ServerPlayer> shotContext(ServerPlayer player,double travel) {return new ModelHitsBase.ShotContext<>(player,travel);}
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
        @Override protected List<Object> gear(Entity target) {return Old.gear(target);}
        @Override protected WornGear.Worn worn(Entity target) {return Old.worn(target);}
        @Override protected boolean[] ntmWorn(Entity target) {return Old.ntmWorn((LivingEntity)target);}
        @Override protected boolean bodyOnly(Entity target) {return Old.bodyOnly(target);}
        @Override protected String key(Entity target) {return ModelHeadKeys.key(target);}
        @Override protected boolean limbEligible(Entity target) {return LimbPolicy.eligible(target.getType());}
        @Override protected boolean visible(Entity target,ModelBox box) {return ModelWool.visible(target,box);}
        @Override protected boolean sheared(Entity target) {return target instanceof Sheep sheep && sheep.isSheared();}
        @Override protected List<ModelBox> filter(Entity target,List<ModelBox> boxes) {return PlaneHitPolicy.filter((LivingEntity)target,AvatarHitPolicy.filter((LivingEntity)target,boxes));}
        @Override protected Entity parent(Entity target) {return ModelPartEntities.parent(target);}
        @Override protected Entity[] parts(Entity target) {return ModelPartEntities.parts(target);}
        @Override protected boolean dragon(Entity target) {return target instanceof EnderDragon;}
        @Override protected Entity[] dragonParts(Entity target) {return ((EnderDragon)target).getSubEntities();}
        @Override protected boolean dragonPart(Entity target) {return target instanceof EnderDragonPart;}
        @Override protected Entity dragonParent(Entity target) {return ((EnderDragonPart)target).parentMob;}
        @Override protected boolean dragonBelongs(Entity part,ModelBox box,Vec3d center) {
            var dragonPart=(EnderDragonPart)part;
            return DragonModelParts.belongs(dragonPart.parentMob,dragonPart,box,Vecs.mc(center));
        }
        @Override protected boolean intersects(Entity target,double radius,Object area) {return target.getBoundingBox().inflate(radius).intersects((AABB)area);}
        @Override protected ModelBox region(Entity target,Vec3d offset) {
            var region=target.getBoundingBox().move(offset.x(),offset.y(),offset.z());
            if(region.getXsize()<=0 || region.getYsize()<=0 || region.getZsize()<=0) return null;
            return ModelHitsBase.region(region.minX,region.minY,region.minZ,region.getXsize(),region.getYsize(),region.getZsize());
        }
        @Override protected Turn turn(Entity target) {return Old.TURNS.get(target.getClass());}
        @Override protected boolean enabled() {return Old.enabled();}
        @Override protected boolean standOldVelocity() {return Old.standOldVelocity;}
        @Override protected Vec3d oldVelocity(Entity target) {return Vecs.of(target.getDeltaMovement());}
        @Override protected int maxBoxes() {return ModelPosePayload.MAX_BOXES;}
        @Override protected double distanceToSqr(Entity from,Entity to) {return from.distanceToSqr(to);}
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
        @Override protected acup.gunfeel.guard.PoseCheck.Whose whose(Entity target) {throw new AssertionError("the guard is off here");}
        @Override protected int ping(ServerPlayer player) {return 0;}
        @Override protected long now() {return 0;}
        @Override protected void logPoseRefused(ServerPlayer observer,Entity target,String why) {throw new AssertionError(why);}
        @Override protected void logGeometryRejected(Entity target,double radius,List<ModelBox> boxes) {
            ModelHitLog.event("server", "geometry_rejected", target, () -> "radius=" + radius + " invalid_cube="
                    + boxes.stream().filter(b -> !b.valid(radius)).findFirst().orElse(null));
        }
        @Override protected void accepted(Entity target,float yaw,List<ModelBox> filtered) {
            var living=(LivingEntity)target;
            MobSmoke.accepted(living, yaw, filtered.stream().filter(b -> ModelWool.visible(living,b)).toList());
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

    }

    interface Work {Object run() throws Exception;}
    static String pointString(Vec3d point) {return "("+point.x()+", "+point.y()+", "+point.z()+")";}
    record Failure(Class<?> type) {}
    private static Object execute(Work work) {
        try {return work.run();}catch(Exception ex){return new Failure(ex.getClass());}
    }
    Object[] both(Work old,Work fresh) {
        trace.clear();Object a=execute(old);var events=List.copyOf(trace);
        trace.clear();Object b=execute(fresh);
        assertFalse(a instanceof Failure,"reference threw: "+a);
        assertFalse(b instanceof Failure,"core threw: "+b);
        assertEquals(bits(a),bits(b));
        assertEquals(events,trace);
        for(String event:events) branches.merge(event,1,Integer::sum);
        return new Object[]{a,b};
    }
    private void seen(String branch){branches.merge(branch,1,Integer::sum);}

    static Object field(Object object,String name) {
        Class<?> type=object instanceof Class<?> c?c:object.getClass();
        while(type!=null) {
            try {var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(object instanceof Class<?>?null:object);}
            catch(NoSuchFieldException e){type=type.getSuperclass();}
            catch(IllegalAccessException e){throw new AssertionError(e);}
        }
        throw new AssertionError(name);
    }
    static Object bits(Object value) {
        if(value==null)return "null";
        // a NaN's sign and payload are the JIT's choice, one NaN
        if(value instanceof Double d)return Double.doubleToLongBits(d);
        if(value instanceof Float f)return Float.floatToIntBits(f);
        if(value instanceof Vec3 p)return List.of(bits(p.x),bits(p.y),bits(p.z));
        if(value instanceof Vec3d p)return List.of(bits(p.x()),bits(p.y()),bits(p.z()));
        if(value instanceof Optional<?> p)return p.isEmpty()?"empty":bits(p.get());
        if(value instanceof Level l)return "level:"+l.number;
        if(value instanceof Entity e)return List.of("entity",e.level.number,e.id,e.uuid);
        if(value instanceof List<?> l)return l.stream().map(ModelHitsSameTest::bits).toList();
        if(value instanceof Map<?,?> m) {
            var out=new ArrayList<>();m.forEach((k,v)->out.add(List.of(bits(k),bits(v))));return out;
        }
        if(value.getClass().isArray()) {
            var out=new ArrayList<>();for(int i=0;i<Array.getLength(value);i++)out.add(bits(Array.get(value,i)));return out;
        }
        if(value instanceof Old.StandPose p)return List.of(bits(p.cache()),bits(p.cos()),bits(p.sin()),bits(p.position()));
        if(value instanceof ModelHitsBase.StandPose p)return List.of(bits(p.cache()),bits(p.cos()),bits(p.sin()),bits(new Vec3d(p.x(),p.y(),p.z())));
        if(value instanceof Old.StandCache || value instanceof ModelHitsBase.StandCache)
            return List.of(bits(field(value,"boxes")),bits(field(value,"yaw")),bits(field(value,"sheared")),bits(field(value,"parts")),bits(field(value,"memo")));
        if(value instanceof Old.PoseAt p)
            return List.of(p.entity(),bits(p.position()),bits(p.yaw()),bits(p.bodyYaw()),bits(p.yRot()),p.age(),p.pose(),bits(p.width()),bits(p.height()),p.tick(),bits(p.boxes()),bits(p.gear()));
        if(value instanceof ModelHitsBase.PoseAt p)
            return List.of(p.entity(),bits(new Vec3d(p.x(),p.y(),p.z())),bits(p.yaw()),bits(p.bodyYaw()),bits(p.yRot()),p.age(),p.pose(),bits(p.width()),bits(p.height()),p.tick(),bits(p.boxes()),bits(p.gear()));
        if(value instanceof Old.ShotContext || value instanceof ModelHitsBase.ShotContext<?>)
            return List.of(bits(field(value,"player")),bits(field(value,"travel")),bits(field(value,"contacts")));
        if(value.getClass().isRecord()) {
            var out=new ArrayList<>();
            for(var c:value.getClass().getRecordComponents()) {
                try {var a=c.getAccessor();a.setAccessible(true);out.add(bits(a.invoke(value)));}
                catch(Exception e){throw new AssertionError(e);}
            }
            return out;
        }
        return value;
    }
    static List<ModelBox> boxes() {
        return List.of(box("root/body",-.25,.6,-.125,.5,.75,.25),
                box("root/head",-.25,1.35,-.25,.5,.5,.5),
                box("root/right_arm",-.5,.6,-.125,.25,.75,.25),
                box("root/left_arm",.25,.6,-.125,.25,.75,.25),
                box("root/right_leg",-.25,0,-.125,.25,.6,.25),
                box("root/left_leg",0,0,-.125,.25,.6,.25),
                box("root/wool",-.26,.59,-.135,.52,.77,.27));
    }
    static ModelBox box(String name,double x,double y,double z,double sx,double sy,double sz) {
        return new ModelBox(name,x,y,z,sx,0,0,0,sy,0,0,0,sz);
    }
    static final class Fixture {
        final Fresh fresh=new Fresh();
        final Level a=new Level(1),b=new Level(2);
        final ServerPlayer observer=a.add(new ServerPlayer(),900);
        final Sheep target=a.add(new Sheep(),17);
        final Entity part=a.add(new Entity(),18);
        final EnderDragon dragon=a.add(new EnderDragon(),33);
        final Entity stranger=a.add(new Entity(),34);
        final List<ModelBox> boxes=boxes();
        Fixture() {
            target.type=new Key("test","marked");
            part.parent=target;part.region=new AABB(-.3,1.2,-.3,.3,2,.3);
            target.parts=new Entity[]{part,null,part};
            dragon.type=new Key("minecraft","ender_dragon");dragon.children=new EnderDragonPart[8];
            for(int i=0;i<8;i++){
                var p=a.add(new EnderDragonPart(),40+i);p.parentMob=dragon;p.parent=dragon;
                p.position=new Vec3(i-3,0,i%2);dragon.children[i]=p;
            }
            dragon.parts=new Entity[]{dragon.children[2],part,null};
        }
        ModelPosePayload packet(Entity e) {
            return new ModelPosePayload(e.id,e.uuid,e.position.x,e.position.y,e.position.z,0,boxes);
        }
    }
    private void receive(Fixture f,ModelPosePayload p) {
        both(()->{Old.receive(f.observer,p);return null;},()->{
            f.fresh.receive(f.observer,p.entity(),p.uuid(),p.x(),p.y(),p.z(),p.yaw(),p.boxes());return null;
        });
    }
    private void put(Fixture f,LivingEntity target,float yaw,List<ModelBox> boxes,long tick) {
        both(()->{Old.putAt(target.level(),target,yaw,boxes,tick);return null;},()->{f.fresh.putAt(target.level(),target,yaw,boxes,tick);return null;});
    }
    private void clip(Fixture f,Entity target,Vec3 from,Vec3 to) {
        var fallback=target.getBoundingBox();
        Object[] result=both(()->Old.clip(target,from,to,fallback),()->freshClip(f,target,from,to,fallback));
        var hit=(Optional<Vec3>)result[0];
        seen(hit.isPresent()?"hit":"miss");
        if(trace.contains("server/clip_fallback") || trace.contains("client/clip_fallback"))seen("fallback");
        if(hit.isPresent()) {
            var p=hit.get();
            Object[] time=both(()->Old.contactTime(target,p),()->f.fresh.contactTime(target,Vecs.of(p)));
            if(Double.isFinite((double)time[0]))seen("contact");
            both(()->Old.head(target,p),()->f.fresh.head(target,Vecs.of(p)));
            both(()->Old.limb(target,p),()->f.fresh.limb(target,Vecs.of(p)));
        }
    }
    static Optional<Vec3> freshClip(Fixture f,Entity target,Vec3 from,Vec3 to,AABB fallback) {
        Vec3d point=f.fresh.clip(target,Vecs.of(from),Vecs.of(to));
        if(point==ModelHitsBase.FALLBACK)return fallback.contains(from)?Optional.of(from):fallback.clip(from,to);
        return point==null?Optional.empty():Optional.of(Vecs.mc(point));
    }
    private void probe(Fixture f) {
        var e=f.target;var fresh=f.fresh;var p=e.position.add(0,1.6,0);
        both(()->Old.hasPose(e),()->fresh.hasPose(e));
        both(()->Old.caught(e.level(),e),()->fresh.caught(e.level(),e));
        both(()->Old.poseAge(e),()->fresh.poseAge(e));
        both(()->Old.standOrigin(e),()->fresh.standOrigin(e));
        both(()->Old.head(e,p),()->fresh.head(e,Vecs.of(p)));
        both(()->Old.limb(e,p),()->fresh.limb(e,Vecs.of(p)));
        both(()->Old.headZones(e),()->fresh.headZones(e));
        both(()->Old.standLimbZones(e),()->fresh.standLimbZones(e));
        both(()->Old.headResolution(e),()->fresh.headResolution(e));
        both(()->Old.limbResolution(e),()->fresh.limbResolution(e));
        both(()->Old.worldBoxes(e),()->fresh.worldBoxes(e));
        both(()->Old.outlines(e),()->fresh.outlines(e));
        both(()->Old.profileParts(e),()->fresh.profileParts(e));
        both(()->Old.standParts(e),()->fresh.standParts(e));
        both(()->Old.standPose(e),()->fresh.standPose(e));
        var area=new AABB(-25,-25,-25,25,25,25);
        var original=List.<Entity>of(e,f.part);
        var order=new ArrayList<Integer>();
        Predicate<Entity> filter=entity->{order.add(entity.id);return entity.id%3!=0;};
        var out=both(()->{order.clear();return List.of(Old.candidates(e.level(),f.stranger,original,area,filter),List.copyOf(order));},
                ()->{order.clear();return List.of(fresh.candidates(e.level(),f.stranger,original,area,filter),List.copyOf(order));});
        clip(f,e,e.position.add(0,1.6,-4),e.position.add(0,1.6,4));
        both(()->List.of(bits(Old.POSES),bits(Old.VIEWS),bits(Old.LIMITS),bits(Old.STAND),bits(Old.SHOOTER.get())),
                ()->List.of(bits(field(fresh,"POSES")),bits(field(fresh,"VIEWS")),bits(field(fresh,"LIMITS")),bits(field(fresh,"STAND")),bits(((ThreadLocal<?>)field(fresh,"SHOOTER")).get())));
    }
    private void reset(Fixture f) {
        Old.SHOOTER.remove();f.fresh.endShot(null);
        Old.POSES.clear();Old.VIEWS.clear();Old.LIMITS.clear();Old.STAND.clear();
        for(String name:List.of("POSES","VIEWS","LIMITS","STAND"))((Map<?,?>)field(f.fresh,name)).clear();
        flags(true,true,true,true);feature=true;Old.standOldVelocity=false;
    }

    @Test
    void sequencesAsBefore() {
        Random random=new Random(0x48382afa8c3L);
        for(int sequence=0;sequence<300;sequence++) {
            var f=new Fixture();reset(f);
            logging=(sequence&1)==0;worldLogging=(sequence&2)==0;
            var contexts=new ArrayDeque<Object[]>();
            put(f,f.target,0,f.boxes,0);
            put(f,f.dragon,0,f.boxes,0);
            for(int step=0;step<60;step++) {
                var e=f.target;var l=e.level();
                int action=random.nextInt(24);
                seen("action:"+action);
                switch(action) {
                    case 0 -> put(f,e,(random.nextFloat()-.5F)*720,f.boxes,l.tick-random.nextInt(7));
                    case 1 -> {
                        both(()->{Old.put(l,e,0,f.boxes);return null;},()->{f.fresh.put(l,e,0,f.boxes);return null;});
                    }
                    case 2 -> receive(f,f.packet(e));
                    case 3 -> receive(f,new ModelPosePayload(e.id,random.nextBoolean()?new UUID(8,9):e.uuid,
                            random.nextBoolean()?Double.NaN:e.position.x,e.position.y,e.position.z,0,f.boxes));
                    case 4 -> {
                        l.tick++;e.tickCount++;e.xo=e.position.x;e.yo=e.position.y;e.zo=e.position.z;
                        e.position=e.position.add(random.nextDouble()*.3-.15,0,random.nextDouble()*.3-.15);
                        both(()->{Old.tick(l);return null;},()->{f.fresh.tick(l);return null;});
                    }
                    case 5 -> e.alive=!e.alive;
                    case 6 -> e.pose=Pose.values()[random.nextInt(Pose.values().length)];
                    case 7 -> {e.width=random.nextBoolean()?.6F:.7F;e.height=random.nextBoolean()?1.8F:1.5F;}
                    case 8 -> {
                        var slot=EquipmentSlot.values()[random.nextInt(6)];
                        e.equipment.put(slot,new Stack(new Item("hbm","piece"+step),slot,false,false));
                    }
                    case 9 -> {l.entities.remove(e.id);e.level=l==f.a?f.b:f.a;e.level.entities.put(e.id,e);}
                    case 10 -> {
                        long tick=random.nextBoolean()?Old.caught(l,e):l.tick+100;
                        both(()->{Old.forget(l,e,tick);return null;},()->{f.fresh.forget(l,e,tick);return null;});
                    }
                    case 11 -> both(()->{Old.clear(l);return null;},()->{f.fresh.clear(l);return null;});
                    case 12 -> contexts.push(both(()->Old.beginShot(f.observer),()->f.fresh.beginShot(f.observer)));
                    case 13 -> {
                        double travel=random.nextBoolean()?8:0;
                        contexts.push(both(()->Old.beginProjectile(f.observer,travel),()->f.fresh.beginProjectile(f.observer,travel)));
                    }
                    case 14 -> contexts.push(both(()->Old.beginShot(e),()->f.fresh.beginShot(e)));
                    case 15 -> {
                        Object[] previous=contexts.isEmpty()?new Object[]{null,null}:contexts.pop();
                        both(()->{Old.endShot((Old.ShotContext)previous[0]);return null;},
                                ()->{f.fresh.endShot((ModelHitsBase.ShotContext<ServerPlayer>)previous[1]);return null;});
                    }
                    case 16 -> {
                        Entity target=random.nextBoolean()?f.part:f.dragon.children[random.nextInt(8)];
                        clip(f,target,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
                    }
                    case 17 -> {
                        flags(random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),random.nextBoolean());
                        Old.standOldVelocity=random.nextBoolean();
                    }
                    case 18 -> {e.yBodyRot=random.nextFloat()*360;e.yRot=random.nextFloat()*360;e.tickCount+=random.nextInt(4);}
                    case 19 -> {e.sheared=!e.sheared;e.hideWool=!e.hideWool;e.drop=!e.drop;}
                    case 20 -> l.tick+=random.nextInt(9);
                    case 21 -> {e.xo=e.position.x-3;e.velocity=new Vec3(0,-.0784,0);e.position=e.position.add(8,0,0);}
                    case 22 -> {f.observer.level=f.observer.level==f.a?f.b:f.a;l.client=!l.client;}
                    case 23 -> clip(f,e,e.position,e.position);
                    default -> throw new AssertionError();
                }
                probe(f);
            }
            reset(f);
        }
        for(int action=0;action<24;action++)assertTrue(branches.getOrDefault("action:"+action,0)>0);
        for(String name:List.of("hit","miss","fallback","server/accepted","server/target_rejected","server/disabled"))
            assertTrue(branches.getOrDefault(name,0)>0,name);
    }

    @Test
    void refusalsViewsContactsAndParts() {
        var f=new Fixture();reset(f);logging=true;worldLogging=true;
        var e=f.target;
        for(String reason:List.of("missing","nonliving","dead","uuid","distance","x","y","z","yaw","displacement","empty","too_many","geometry","filtered")) {
            f.a.tick+=2;
            var good=f.packet(e);ModelPosePayload p=good;
            switch(reason) {
                case "missing" -> p=new ModelPosePayload(-1,e.uuid,0,0,0,0,f.boxes);
                case "nonliving" -> p=f.packet(f.stranger);
                case "dead" -> e.alive=false;
                case "uuid" -> p=new ModelPosePayload(e.id,new UUID(55,66),0,0,0,0,f.boxes);
                case "distance" -> f.observer.position=new Vec3(1000,0,0);
                case "x" -> p=new ModelPosePayload(e.id,e.uuid,Double.NaN,0,0,0,f.boxes);
                case "y" -> p=new ModelPosePayload(e.id,e.uuid,0,Double.POSITIVE_INFINITY,0,0,f.boxes);
                case "z" -> p=new ModelPosePayload(e.id,e.uuid,0,0,Double.NEGATIVE_INFINITY,0,f.boxes);
                case "yaw" -> p=new ModelPosePayload(e.id,e.uuid,0,0,0,Float.NaN,f.boxes);
                case "displacement" -> p=new ModelPosePayload(e.id,e.uuid,5,0,0,0,f.boxes);
                case "empty" -> p=new ModelPosePayload(e.id,e.uuid,0,0,0,0,List.of());
                case "too_many" -> p=new ModelPosePayload(e.id,e.uuid,0,0,0,0,Collections.nCopies(129,f.boxes.getFirst()));
                case "geometry" -> p=new ModelPosePayload(e.id,e.uuid,0,0,0,0,List.of(box("bad",Double.NaN,0,0,1,1,1)));
                case "filtered" -> e.drop=true;
            }
            receive(f,p);
            if(reason.equals("filtered"))assertTrue(trace.contains("plane:"+e.id));
            else assertTrue(trace.contains("server/"+(reason.equals("geometry")?"geometry_rejected":"target_rejected")),reason);
            seen("refusal:"+reason);e.alive=true;e.drop=false;f.observer.position=Vec3.ZERO;
        }
        f.a.tick+=2;
        for(int i=0;i<33;i++)receive(f,f.packet(e));
        assertTrue(trace.contains("server/rate_rejected"));seen("refusal:rate");
        feature=false;receive(f,f.packet(e));assertTrue(trace.contains("server/disabled"));seen("refusal:disabled");feature=true;
        f.a.tick+=2;receive(f,f.packet(e));
        var previous=both(()->Old.beginProjectile(f.observer,8),()->f.fresh.beginProjectile(f.observer,8));
        f.a.tick++;
        var origins=both(()->Old.standOrigin(e),()->f.fresh.standOrigin(e));
        assertEquals(bits(Vec3.ZERO),bits(origins[0]));seen("view");
        clip(f,e,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        assertTrue(branches.getOrDefault("contact",0)>0);
        // The contact list caps at 32, with the newest matching point searched first.
        for(int i=0;i<35;i++)clip(f,e,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        assertEquals(32,Old.SHOOTER.get().contacts.get(e.uuid).size());
        both(()->field(Old.SHOOTER.get(),"contacts"),()->field(((ThreadLocal<?>)field(f.fresh,"SHOOTER")).get(),"contacts"));
        clip(f,f.part,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        f.part.region=new AABB(0,0,0,0,0,0);clip(f,f.part,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        f.part.region=new AABB(10,10,10,11,11,11);clip(f,f.part,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        var dragonBoxes=List.of(box("root/head",-.25,1.35,-.25,.5,.5,.5),box("root/neck",-.3,.8,-.3,.6,.5,.6),
                box("root/body",-.5,0,-.5,1,.8,1),box("root/tail0",-.1,0,1,.2,.2,1),box("root/wing",1,0,0,2,.1,1));
        put(f,f.dragon,0,dragonBoxes,f.a.tick);
        for(var part:f.dragon.children)clip(f,part,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
        var area=new AABB(-30,-30,-30,30,30,30);
        var original=List.<Entity>of(f.dragon.children[2],f.part);
        var order=new ArrayList<Integer>();
        Predicate<Entity> select=entity->{order.add(entity.id);return entity.id!=44;};
        Object[] candidates=both(()->{order.clear();return List.of(Old.candidates(f.a,f.dragon.children[1],original,area,select),List.copyOf(order));},
                ()->{order.clear();return List.of(f.fresh.candidates(f.a,f.dragon.children[1],original,area,select),List.copyOf(order));});
        assertEquals(List.of(40,42,43,44,45,46,47,42,18,33),order.subList(order.indexOf(40),order.size()));
        probe(f);
        both(()->{Old.endShot((Old.ShotContext)previous[0]);return null;},
                ()->{f.fresh.endShot((ModelHitsBase.ShotContext<ServerPlayer>)previous[1]);return null;});
        clip(f,e,new Vec3(3,3,-4),new Vec3(3,3,4));
        Old.standOldVelocity=true;e.velocity=new Vec3(.1,-.0784,.2);
        receive(f,f.packet(e));receive(f,f.packet(e));
        f.a.tick++;e.position=new Vec3(.1,0,.2);receive(f,f.packet(e));probe(f);
        f.a.tick+=7;receive(f,f.packet(e));probe(f);
        var movingShot=both(()->Old.beginProjectile(f.observer,8),()->f.fresh.beginProjectile(f.observer,8));
        // Keep a view alive while its authoritative origin advances, then expire it by tick.
        f.a.tick++;e.xo=e.position.x;e.yo=e.position.y;e.zo=e.position.z;
        e.position=e.position.add(.125,0,-.125);
        both(()->{Old.tick(f.a);return null;},()->{f.fresh.tick(f.a);return null;});probe(f);
        f.a.tick+=6;
        both(()->{Old.tick(f.a);return null;},()->{f.fresh.tick(f.a);return null;});probe(f);
        both(()->{Old.endShot((Old.ShotContext)movingShot[0]);return null;},
                ()->{f.fresh.endShot((ModelHitsBase.ShotContext<ServerPlayer>)movingShot[1]);return null;});
        for(String name:List.of("hit","miss","contact","view","refusal:rate","refusal:disabled",
                "refusal:missing","refusal:nonliving","refusal:dead","refusal:uuid","refusal:distance","refusal:x",
                "refusal:y","refusal:z","refusal:yaw","refusal:displacement","refusal:empty","refusal:too_many",
                "refusal:geometry","refusal:filtered"))assertTrue(branches.getOrDefault(name,0)>0,name);
    }

    @Test
    void exactPositionsCachesGearAndFallback() {
        var f=new Fixture();reset(f);
        for(double x:new double[]{0.0,-0.0,Double.NaN,Double.longBitsToDouble(0x7ff8000000000042L)}) {
            f.target.position=new Vec3(x,0,-0.0);put(f,f.target,-0.0F,f.boxes,f.a.tick);
            both(()->Old.POSES,()->field(f.fresh,"POSES"));
            f.target.position=new Vec3(-0.0,0,0.0);
            both(()->{Old.tick(f.a);return null;},()->{f.fresh.tick(f.a);return null;});
            probe(f);
        }
        f.target.position=Vec3.ZERO;put(f,f.target,0,f.boxes,0);
        Object[] pose=both(()->Old.standPose(f.target),()->f.fresh.standPose(f.target));
        var oldCache=((Old.StandPose)pose[0]).cache();
        var newCache=((ModelHitsBase.StandPose)pose[1]).cache();
        oldCache.memo="memo";newCache.memo="memo";
        f.target.position=new Vec3(.1,0,.1);
        pose=both(()->Old.standPose(f.target),()->f.fresh.standPose(f.target));
        assertSame(oldCache,((Old.StandPose)pose[0]).cache());assertSame(newCache,((ModelHitsBase.StandPose)pose[1]).cache());
        f.target.sheared=true;f.target.hideWool=true;probe(f);
        pose=both(()->Old.standPose(f.target),()->f.fresh.standPose(f.target));
        assertNotSame(oldCache,((Old.StandPose)pose[0]).cache());assertNotSame(newCache,((ModelHitsBase.StandPose)pose[1]).cache());
        for(EquipmentSlot slot:EquipmentSlot.values()) {
            var item=new Item("hbm","piece");
            for(Stack stack:List.of(new Stack(item,slot,false,false),new Stack(item,slot,true,false),
                    new Stack(new BlockItem(new Block()),null,false,false),
                    new Stack(new BlockItem(new AbstractSkullBlock(SkullBlock.Types.SKELETON)),null,false,false),
                    new Stack(new BlockItem(new AbstractSkullBlock(SkullBlock.Types.DRAGON)),null,false,false),Stack.EMPTY)) {
                f.target.equipment.put(slot,stack);put(f,f.target,0,f.boxes,0);probe(f);
            }
        }
        // A mesh follows the same path, including its profile vertices and contours.
        var mesh=ModelMesh.register(new ModelMesh(new float[]{0,0,0,1,0,0,0,1,0}));
        var meshBox=new ModelBox("mesh/Head",-.25,1.35,-.25,.5,0,0,0,.5,0,0,0,.5,mesh.id());
        put(f,f.target,0,List.of(meshBox),0);probe(f);
        for(Key type:List.of(new Key("hbm","entity_fbi"),new Key("test","no_limbs"),new Key("test","unknown"))) {
            f.target.type=type;put(f,f.target,0,f.boxes,0);probe(f);
        }
        f.target.uuid=new UUID(99,99);probe(f);
        both(()->{Old.tick(f.a);return null;},()->{f.fresh.tick(f.a);return null;});probe(f);
        put(f,f.target,0,List.of(),0);probe(f);
        var none=HeadProfiles.all().entrySet().stream().filter(e->e.getValue().none()).findFirst();
        assertTrue(none.isPresent());
        var name=none.get().getKey().split(":",2);f.target.type=new Key(name[0],name[1]);probe(f);
        both(()->Old.head(f.target,null),()->f.fresh.head(f.target,null));
        both(()->Old.limb(f.target,null),()->f.fresh.limb(f.target,null));
        both(()->Old.head(f.stranger,Vec3.ZERO),()->f.fresh.head(f.stranger,Vec3d.ZERO));
        both(()->Old.contactTime(f.target,null),()->f.fresh.contactTime(f.target,null));
        both(()->{Old.clear(f.a);return null;},()->{f.fresh.clear(f.a);return null;});
        clip(f,f.target,f.target.position,f.target.position);
        clip(f,f.target,new Vec3(0,1,-4),new Vec3(0,1,4));
        clip(f,f.target,new Vec3(5,5,-4),new Vec3(5,5,4));
        assertTrue(branches.getOrDefault("fallback",0)>0);
    }

    @Test
    void everyTurnAndStandCacheBound() {
        var f=new Fixture();reset(f);
        int id=100;
        for(LivingEntity e:List.of(new LivingEntity(),new EntityWormBaseNT(),new EntityPlasticBag(),
                new EntityFBIDrone(),new EntityUFO(),new EntityHunterChopper())) {
            f.a.add(e,id++);
            for(boolean client:new boolean[]{false,true}) {
                f.a.client=client;e.yBodyRot=170;e.yRot=-179;e.tickCount=23;
                put(f,e,135,f.boxes,0);
                e.yBodyRot=-175;e.yRot=170;e.tickCount+=4;
                both(()->Old.worldBoxes(e),()->f.fresh.worldBoxes(e));
                both(()->Old.headZones(e),()->f.fresh.headZones(e));
                both(()->Old.standPose(e),()->f.fresh.standPose(e));
                clip(f,e,new Vec3(0,1.6,-4),new Vec3(0,1.6,4));
            }
        }
        reset(f);f.a.client=false;
        for(int n=0;n<4099;n++) {
            var e=f.a.add(new LivingEntity(),10000+n);
            put(f,e,0,f.boxes,0);
            both(()->Old.standPose(e),()->f.fresh.standPose(e));
        }
        assertEquals(2,Old.STAND.get(f.a).size());
        both(()->Old.STAND,()->field(f.fresh,"STAND"));
    }

    @Test
    void markedHeadLimbsAndWornPieces() {
        var f=new Fixture();reset(f);var e=f.target;
        put(f,e,0,f.boxes,0);
        var head=new Vec3(0,1.6,-.25);var arm=new Vec3(-.375,1,-.125);
        Object[] hit=both(()->Old.head(e,head),()->f.fresh.head(e,Vecs.of(head)));
        assertTrue(((ModelHeads.Hit)hit[0]).head());assertEquals("dataset",((ModelHeads.Hit)hit[0]).source());
        var limb=both(()->Old.limb(e,arm),()->f.fresh.limb(e,Vecs.of(arm)));assertEquals(true,limb[0]);
        var drawn=new ArrayList<>(f.boxes);
        drawn.add(box("root/head/armor/draws/0",-.3,1.3,-.3,.6,.6,.6));
        drawn.add(box("root/right_arm/armor/draws/0",-.55,.55,-.175,.35,.85,.35));
        drawn.add(box("mesh/Helmet",-.4,1.25,-.4,.8,.7,.8));
        drawn.add(box("mesh/Chest",-.35,.5,-.2,.7,.9,.4));
        drawn.add(box("mesh/LeftArm",.2,.5,-.2,.35,.9,.4));
        profile("hbm:entity_fbi");
        for(Key type:List.of(new Key("test","marked"),new Key("hbm","entity_fbi"))) {
            e.type=type;
            for(boolean suits:new boolean[]{false,true})for(boolean helmet:new boolean[]{false,true}) {
                flags(true,suits,helmet,true);
                e.equipment.put(EquipmentSlot.HEAD,new Stack(new Item("hbm","helmet"),EquipmentSlot.HEAD,false,false));
                e.equipment.put(EquipmentSlot.CHEST,new Stack(new Item("hbm","chest"),EquipmentSlot.CHEST,false,false));
                for(List<ModelBox> boxes:List.of(f.boxes,List.copyOf(drawn))) {
                    put(f,e,0,boxes,0);probe(f);
                    for(Vec3 point:List.of(new Vec3(0,1.6,-.3),new Vec3(0,1.6,-.4),new Vec3(0,.9,-.2),new Vec3(-.55,1,0))) {
                        both(()->Old.head(e,point),()->f.fresh.head(e,Vecs.of(point)));
                        both(()->Old.limb(e,point),()->f.fresh.limb(e,Vecs.of(point)));
                    }
                }
            }
        }
    }

    static final class FreshAPI {
        static synchronized Optional<Vec3> clip(Fixture f,Vec3 from,Vec3 to,AABB fallback) {
            return freshClip(f,f.target,from,to,fallback);
        }
        static synchronized ModelHeads.Hit head(Fixture f,Vec3 point) {return f.fresh.head(f.target,Vecs.of(point));}
        static synchronized List<ModelBox> worldBoxes(Fixture f) {return f.fresh.worldBoxes(f.target);}
        static synchronized List<Entity> candidates(Fixture f,List<Entity> original,AABB area,Predicate<Entity> filter) {
            return f.fresh.candidates(f.a,null,original,area,filter);
        }
        static synchronized void tick(Fixture f) {f.fresh.tick(f.a);}
    }

    // Run explicitly on the test class path; no benchmark runs with the tests.
    // Use -XX:-TieredCompilation -Xbatch for C2.
    static final class C2 {
        static volatile Object sink;
        public static void main(String[] args) throws Exception {
            var test=new ModelHitsSameTest();test.keepState();
            try {
                captureTrace=false;logging=false;worldLogging=false;
                var f=new Fixture();test.reset(f);Old.put(f.a,f.target,0,f.boxes);f.fresh.put(f.a,f.target,0,f.boxes);
                var from=new Vec3(0,1.6,-4);var to=new Vec3(0,1.6,4);var headAt=new Vec3(0,1.6,-.25);
                var area=new AABB(-20,-20,-20,20,20,20);
                var fallback=f.target.getBoundingBox();var original=List.<Entity>of();
                Predicate<Entity> filter=e->true;
                Runnable[] old={
                    ()->sink=Old.clip(f.target,from,to,fallback),()->sink=Old.head(f.target,headAt),
                    ()->sink=Old.worldBoxes(f.target),()->sink=Old.candidates(f.a,null,original,area,filter),()->Old.tick(f.a)};
                Runnable[] fresh={
                    ()->sink=FreshAPI.clip(f,from,to,fallback),()->sink=FreshAPI.head(f,headAt),
                    ()->sink=FreshAPI.worldBoxes(f),()->sink=FreshAPI.candidates(f,original,area,filter),()->FreshAPI.tick(f)};
                String[] names={"clip","head","worldBoxes","candidates","tick"};
                for(int i=0;i<names.length;i++) {
                    for(int j=0;j<12000;j++){old[i].run();fresh[i].run();}
                    long[] before=new long[11],after=new long[11];
                    for(int round=0;round<11;round++) {
                        if((round&1)==0){before[round]=time(old[i]);after[round]=time(fresh[i]);}
                        else {after[round]=time(fresh[i]);before[round]=time(old[i]);}
                    }
                    Arrays.sort(before);Arrays.sort(after);
                    System.out.println(names[i]+" old_ns="+before[5]/3000.0+" core_ns="+after[5]/3000.0
                            +" old_min="+before[0]/3000.0+" core_min="+after[0]/3000.0
                            +" old_bytes="+bytes(old[i])+" core_bytes="+bytes(fresh[i]));
                }
            } finally {captureTrace=true;sink=null;test.putStateBack();}
        }
        static long bytes(Runnable work) {
            var mx=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
            long at=mx.getCurrentThreadAllocatedBytes();for(int i=0;i<3000;i++)work.run();
            return (mx.getCurrentThreadAllocatedBytes()-at)/3000;
        }
        static long time(Runnable work){long at=System.nanoTime();for(int i=0;i<3000;i++)work.run();return System.nanoTime()-at;}
    }
}
