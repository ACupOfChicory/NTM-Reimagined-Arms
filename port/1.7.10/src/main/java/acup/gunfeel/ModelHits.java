package acup.gunfeel;

import acup.gunfeel.ModelTurns.Turn;
import acup.gunfeel.host.Body;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityDragonPart;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * 1.7.10's model hitboxes (26.2's ModelHits): core's ModelHitsBase on World, Entity and EntityPlayerMP. A client sends
 * the poses it draws (ModelPosePayload), the server keeps them and crosses its bullets' segments with them.
 *
 * <p>The place is the feet's (Body.y: posY - yOffset), the same on both sides and where RendererLivingEntity draws the
 * model from. 1.7.10 has no Pose: the posture is the Body's stance (a player's sneaking, sleeping, the mod's prone).
 */
public final class ModelHits {
    public static final class ShotContext extends ModelHitsBase.ShotContext<EntityPlayerMP> {
        private ShotContext(EntityPlayerMP player, double travel) {
            super(player, travel);
        }
    }

    private ModelHits() {}

    public static ShotContext beginShot(Entity owner) {
        return (ShotContext) BASE.beginShot(owner);
    }

    public static ShotContext beginProjectile(Entity owner, double travel) {
        return (ShotContext) BASE.beginProjectile(owner, travel);
    }

    public static void endShot(ShotContext previous) {
        BASE.endShot(previous);
    }

    public static double contactTime(Entity target, Vec3 point) {
        return BASE.contactTime(target, point == null ? null : of(point));
    }

    /**
     * Not the entity's UUID: 1.7.10 tells a client no mob's UUID (its own is a random one), so both sides take one made
     * of the entity's number, the server's on the client too and not used again while the server runs. Only inside the
     * hitboxes (the pose packet, a kept pose, a shot's contacts); never Body.uuid(), which is getUniqueID() and counts
     * DamageCap, EuphImmunity and BalanceLog.
     */
    public static UUID uuid(Entity target) {
        return new UUID(0x1710L, target.getEntityId());
    }

    public static boolean enabled() {
        return (!MobBenchMetrics.ENABLED || MobBenchMetrics.mode != 0)
                && acup.gunfeel.compat.Feature.MODEL_HITBOXES.on() && ReaimTimes.flag("modelHitboxes", true);
    }

    public static synchronized void receive(EntityPlayerMP observer, ModelPosePayload p) {
        BASE.receive(observer, p.entity(), p.uuid(), p.x(), p.y(), p.z(), p.yaw(), p.boxes());
    }

    public static double radius(Entity target) {
        return BASE.radius(target);
    }

    public static synchronized void put(World level, EntityLivingBase target, float yaw, List<ModelBox> boxes) {
        BASE.put(level, target, yaw, boxes);
    }

    public static synchronized void tick(World level) {
        BASE.tick(level);
    }

    /** the game tick the pose kept for this entity was caught, or Long.MIN_VALUE: none */
    public static synchronized long caught(World level, Entity target) {
        return BASE.caught(level, target);
    }

    public static synchronized void forget(World level, Entity target, long tick) {
        BASE.forget(level, target, tick);
    }

    public static synchronized void clear(World level) {
        BASE.clear(level);
    }

    /** the entities a bullet's way through {@code area} may meet: {@code original} and those whose model reaches in */
    public static synchronized List<Entity> candidates(World level, Entity except, List<Entity> original, AxisAlignedBB area,
            java.util.function.Predicate<Entity> filter) {
        return BASE.candidates(level, except, original, area, filter);
    }

    public static synchronized boolean hasPose(Entity target) {
        return BASE.hasPose(target);
    }

    public static synchronized ModelHeads.Hit head(Entity target, Vec3 point) {
        return BASE.head(target, point == null ? null : of(point));
    }

    static synchronized boolean limb(Entity target, Vec3 point) {
        return BASE.limb(target, point == null ? null : of(point));
    }

    public static synchronized List<HeadZone> headZones(Entity target) {
        return BASE.headZones(target);
    }

    public static synchronized ModelHeads.Resolution headResolution(Entity target) {
        return BASE.headResolution(target);
    }

    public static synchronized List<Vec3d[]> outlines(Entity target) {
        return BASE.outlines(target);
    }

    public static synchronized List<ModelBox> worldBoxes(Entity target) {
        return BASE.worldBoxes(target);
    }

    /**
     * where the segment meets the target's model: its point, empty for a miss of the model, and without a pose kept
     * where it meets {@code fallback} (the entity's box)
     */
    public static synchronized Optional<Vec3> clip(Entity target, Vec3 from, Vec3 to, AxisAlignedBB fallback) {
        var point = BASE.clip(target, of(from), of(to));
        if (point == ModelHitsBase.FALLBACK) {
            if (fallback.isVecInside(from)) return Optional.of(from);
            var hit = fallback.calculateIntercept(from, to);
            return hit == null ? Optional.empty() : Optional.of(hit.hitVec);
        }
        return point == null ? Optional.empty() : Optional.of(mc(point));
    }

    /** where the segment meets the target's model, null for a miss of it, ModelHitsBase.FALLBACK for no pose to take */
    static synchronized Vec3d clipModel(Entity target, Vec3 from, Vec3 to) {
        return BASE.clip(target, of(from), of(to));
    }

    static Vec3d of(Vec3 v) {
        return new Vec3d(v.xCoord, v.yCoord, v.zCoord);
    }

    static Vec3 mc(Vec3d v) {
        return Vec3.createVectorHelper(v.x(), v.y(), v.z());
    }

    // how a mob's renderer turns it: ModelTurns.Turn
    private static final ClassValue<Turn> TURNS = new ClassValue<>() {
        @Override protected Turn computeValue(Class<?> type) {
            return turn(type);
        }
    };

    static Turn turn(Class<?> type) {
        if (com.hbm.entity.mob.botprime.EntityWormBaseNT.class.isAssignableFrom(type)) return Turn.WORM;
        if (com.hbm.entity.mob.EntityPlasticBag.class.isAssignableFrom(type)) return Turn.YAW_BACK;
        if (com.hbm.entity.mob.EntityFBIDrone.class.isAssignableFrom(type)) return Turn.FIXED;
        if (com.hbm.entity.mob.EntityUFO.class.isAssignableFrom(type)) return Turn.SPIN;
        if (com.hbm.entity.mob.EntityHunterChopper.class.isAssignableFrom(type)) return Turn.YAW;
        return Turn.BODY;
    }

    /**
     * The angle a client takes a pose at: the body's, as rotateCorpse turns the model; a mob drawn by its yaw, the yaw
     * as its renderer interpolates it (RenderHunterChopper, RenderPlasticBag). 1.7.10 does not send the body: the
     * client works its own out, up to 50 degrees off the yaw while the mob stands.
     */
    public static float takenYaw(EntityLivingBase e, float body, float partial) {
        Turn t = TURNS.get(e.getClass());
        return t == Turn.YAW || t == Turn.YAW_BACK ? e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * partial : body;
    }

    // What the target wears, on its hitbox (WornGear): on unless the server turns modelHitboxesWorn off. 1.7.10's
    // RenderBiped and RenderPlayer draw an ItemArmor for its slot as a render pass; on the head a skull (1.0625 times
    // larger) or a block (a pumpkin).
    static WornGear.Worn worn(Entity target) {
        if (!(target instanceof EntityLivingBase living) || !ReaimTimes.flag("modelHitboxesWorn", true)) return WornGear.Worn.NOTHING;
        return new WornGear.Worn(wornHead(living), armor(living, 1), armor(living, 2), armor(living, 3));
    }

    // armorType: 0 the helmet, 1 the chestplate, 2 the leggings, 3 the boots (ItemArmor's); its slot 4 - armorType
    private static boolean armor(EntityLivingBase living, int armorType) {
        var stack = living.getEquipmentInSlot(4 - armorType);
        if (stack == null) return false;
        var item = stack.getItem();
        if (item instanceof net.minecraft.item.ItemArmor armor) return armor.armorType == armorType;
        // another mod's piece that is no ItemArmor names its slot through Forge's hook; not a block or a skull (Forge
        // takes a pumpkin and a skull as valid on the head too)
        return !(item instanceof net.minecraft.item.ItemBlock) && item != net.minecraft.init.Items.skull && item.isValidArmor(stack, armorType, living);
    }

    private static WornGear.Head wornHead(EntityLivingBase living) {
        var stack = living.getEquipmentInSlot(4);
        if (stack == null) return WornGear.Head.NONE;
        if (armor(living, 0)) return WornGear.Head.ARMOR;
        if (stack.getItem() == net.minecraft.init.Items.skull) return WornGear.Head.OLD_SKULL;
        return stack.getItem() instanceof net.minecraft.item.ItemBlock ? WornGear.Head.BLOCK : WornGear.Head.NONE;
    }

    private static final boolean[] NONE_WORN = new boolean[4];

    /** which slots (head, chest, legs, feet) hold an NTM piece; one shared array of falses when none does */
    static boolean[] ntmWorn(EntityLivingBase target) {
        boolean[] out = null;
        for (int i = 0; i < 4; i++) {
            var stack = target.getEquipmentInSlot(4 - i);
            if (stack == null || !ntm(stack.getItem())) continue;
            if (out == null) out = new boolean[4];
            out[i] = true;
        }
        return out == null ? NONE_WORN : out;
    }

    private static boolean ntm(Item item) {
        Object name = Item.itemRegistry.getNameForObject(item);
        return name != null && name.toString().startsWith("hbm:");
    }

    // The mob AI's bots (NTM's FBI agent and test dummy): hit where the body and the armour are drawn, what they wear
    // growing no box (ModelHitsBase.layered)
    static boolean bodyOnly(Entity target) {
        return target instanceof com.hbm.entity.mob.EntityFBI || target instanceof com.hbm.entity.mob.EntityDummy;
    }

    // What it wore when the pose was caught: the armour passes are in the boxes, so a pose outlives no change of them.
    // 1.7.10's slots 4 (the helmet) down to 1 (the boots); a skull's kind is the stack's damage (wear on armour is
    // damage too, and changes nothing drawn)
    private static List<Object> gear(Entity target) {
        if (!(target instanceof EntityLivingBase living)) return List.of();
        var gear = new ArrayList<Object>(8);
        for (int slot = 4; slot >= 1; slot--) {
            ItemStack stack = living.getEquipmentInSlot(slot);
            gear.add(stack == null ? "" : stack.getItem());
            gear.add(stack == null || !stack.getHasSubtypes() ? 0 : stack.getItemDamage());
        }
        return gear;
    }

    private static Body body(Entity target) {
        return EntityBody.of(target);
    }

    private static String pointString(Vec3d point) {
        return "(" + point.x() + ", " + point.y() + ", " + point.z() + ")";
    }

    static final ModelHitsBase<World, Entity, EntityPlayerMP> BASE = new ModelHitsBase<>() {
        @Override protected EntityPlayerMP player(Entity owner) {return owner instanceof EntityPlayerMP player ? player : null;}
        @Override protected ModelHitsBase.ShotContext<EntityPlayerMP> shotContext(EntityPlayerMP player, double travel) {return new ModelHits.ShotContext(player, travel);}
        @Override protected World level(Entity target) {return target.worldObj;}
        @Override protected Entity entity(World level, int id) {return level.getEntityByID(id);}
        @Override protected long time(World level) {return level.getTotalWorldTime();}
        @Override protected boolean client(World level) {return level.isRemote;}
        @Override protected int id(Entity target) {return target.getEntityId();}
        @Override protected UUID uuid(Entity target) {return ModelHits.uuid(target);}
        @Override protected boolean alive(Entity target) {return target.isEntityAlive();}
        @Override protected boolean living(Entity target) {return target instanceof EntityLivingBase;}
        @Override protected double x(Entity target) {return target.posX;}
        @Override protected double y(Entity target) {return body(target).y();}
        @Override protected double z(Entity target) {return target.posZ;}
        @Override protected double oldX(Entity target) {return target.prevPosX;}
        @Override protected double oldY(Entity target) {return target.prevPosY - target.yOffset + target.ySize;}
        @Override protected double oldZ(Entity target) {return target.prevPosZ;}
        @Override protected float bodyYaw(Entity target) {return ((EntityLivingBase) target).renderYawOffset;}
        @Override protected float yRot(Entity target) {return target.rotationYaw;}
        @Override protected int age(Entity target) {return target.ticksExisted;}
        @Override protected Object posture(Entity target) {return body(target).stance();}
        @Override protected float width(Entity target) {return target.width;}
        @Override protected float height(Entity target) {return target.height;}
        @Override protected float eyeHeight(Entity target) {return body(target).eyeHeight();}
        @Override protected List<Object> gear(Entity target) {return ModelHits.gear(target);}
        @Override protected WornGear.Worn worn(Entity target) {return ModelHits.worn(target);}
        @Override protected boolean[] ntmWorn(Entity target) {return ModelHits.ntmWorn((EntityLivingBase) target);}
        @Override protected boolean bodyOnly(Entity target) {return ModelHits.bodyOnly(target);}
        @Override protected String key(Entity target) {return ModelHeadKeys.key(target);}
        @Override protected boolean limbEligible(Entity target) {return target instanceof EntityLivingBase living && LimbPolicy.eligible(living);}
        @Override protected boolean visible(Entity target, ModelBox box) {return ModelWool.visible(target, box);}
        @Override protected boolean sheared(Entity target) {return target instanceof EntitySheep sheep && sheep.getSheared();}
        @Override protected List<ModelBox> filter(Entity target, List<ModelBox> boxes) {
            var living = (EntityLivingBase) target;
            return PlaneHitPolicy.filter(living, AvatarHitPolicy.filter(living, boxes));
        }
        @Override protected Entity parent(Entity target) {return ModelPartEntities.parent(target);}
        @Override protected Entity[] parts(Entity target) {return ModelPartEntities.parts(target);}
        @Override protected boolean dragon(Entity target) {return target instanceof EntityDragon;}
        @Override protected Entity[] dragonParts(Entity target) {return ((EntityDragon) target).dragonPartArray;}
        @Override protected boolean dragonPart(Entity target) {return target instanceof EntityDragonPart part && part.entityDragonObj instanceof EntityDragon;}
        @Override protected Entity dragonParent(Entity target) {return (Entity) ((EntityDragonPart) target).entityDragonObj;}
        @Override protected boolean dragonBelongs(Entity part, ModelBox box, Vec3d center) {
            var dragon = (EntityDragon) ((EntityDragonPart) part).entityDragonObj;
            return DragonModelParts.belongs(dragon, part, box, center);
        }
        @Override protected boolean intersects(Entity target, double radius, Object area) {
            return target.boundingBox.expand(radius, radius, radius).intersectsWith((AxisAlignedBB) area);
        }
        @Override protected ModelBox region(Entity target, Vec3d offset) {
            var b = target.boundingBox;
            double w = b.maxX - b.minX, h = b.maxY - b.minY, d = b.maxZ - b.minZ;
            if (w <= 0 || h <= 0 || d <= 0) return null;
            return ModelHitsBase.region(b.minX + offset.x(), b.minY + offset.y(), b.minZ + offset.z(), w, h, d);
        }
        @Override protected Turn turn(Entity target) {return TURNS.get(target.getClass());}
        @Override protected boolean enabled() {return ModelHits.enabled();}
        @Override protected boolean standOldVelocity() {return false;}
        @Override protected Vec3d oldVelocity(Entity target) {return new Vec3d(target.motionX, target.motionY, target.motionZ);}
        @Override protected int maxBoxes() {return ModelPosePayload.MAX_BOXES;}
        @Override protected double distanceToSqr(Entity from, Entity to) {return from.getDistanceSqToEntity(to);}
        @Override protected void packetReceived() {ModelHitLog.count("server", "packet_received");}
        @Override protected void logDisabled(EntityPlayerMP observer, int packetEntity) {
            ModelHitLog.event("server", "disabled", observer, () -> "packet_entity=" + packetEntity);
        }
        @Override protected void logRateRejected(EntityPlayerMP observer, long[] rate, long tick) {
            ModelHitLog.event("server", "rate_rejected", observer, () -> "packets=" + rate[1] + " tick=" + tick);
        }
        @Override protected void logTargetRejected(EntityPlayerMP observer, Entity target, int packetEntity, UUID packetUuid,
                double x, double y, double z, float yaw, List<ModelBox> boxes) {
            ModelHitLog.event("server", "target_rejected", target, () -> "observer=" + observer.getEntityId()
                    + " packet_entity=" + packetEntity + " packet_uuid=" + packetUuid
                    + " alive=" + (target != null && target.isEntityAlive())
                    + " distance2=" + (target == null ? -1 : observer.getDistanceSqToEntity(target))
                    + " packet_pos=" + x + "," + y + "," + z
                    + " target_pos=" + (target == null ? null : target.posX + "," + body(target).y() + "," + target.posZ)
                    + " yaw=" + yaw + " cubes=" + boxes.size());
        }
        @Override protected void logGeometryRejected(Entity target, double radius, List<ModelBox> boxes) {
            ModelHitLog.event("server", "geometry_rejected", target, () -> "radius=" + radius + " invalid_cube="
                    + boxes.stream().filter(b -> !b.valid(radius)).findFirst().orElse(null));
        }
        @Override protected void accepted(Entity target, float yaw, List<ModelBox> filtered) {}
        @Override protected void logAccepted(EntityPlayerMP observer, Entity target, List<ModelBox> boxes, long tick, double x, double y, double z) {
            ModelHitLog.event("server", "accepted", target, () -> "observer=" + observer.getEntityId() + " cubes=" + boxes.size()
                    + " tick=" + tick + " rendered=" + x + "," + y + "," + z + " first_cube=" + boxes.get(0));
        }
        @Override protected void logFallback(Entity target, ModelHitsBase.PoseAt p, Vec3d from, Vec3d to) {
            ModelHitLog.event(target.worldObj.isRemote ? "client" : "server", "clip_fallback", target,
                    () -> "enabled=" + enabled() + " has_pose=" + (p != null)
                            + " age=" + (p == null ? -1 : target.worldObj.getTotalWorldTime() - p.tick())
                            + " stored_pose=" + (p == null ? null : p.pose()) + " current_pose=" + body(target).stance()
                            + " stored_size=" + (p == null ? "none" : p.width() + "," + p.height())
                            + " current_size=" + target.width + "," + target.height
                            + " from=" + pointString(from) + " to=" + pointString(to));
        }
        @Override protected void logClip(Entity target, ModelHitsBase.PoseAt p, double nearest, String part, Vec3d rootOrigin, Entity root, Vec3d from, Vec3d to) {
            ModelHitLog.event(target.worldObj.isRemote ? "client" : "server", "clip_model", target,
                    () -> "result=" + (Double.isFinite(nearest) ? "hit" : "miss") + " part=" + part + " t=" + nearest
                            + " cubes=" + p.boxes().size() + " age=" + (target.worldObj.getTotalWorldTime() - p.tick())
                            + " shooter=" + (shooter() == null ? "none" : shooter().getEntityId())
                            + " origin=" + pointString(rootOrigin) + " from=" + pointString(from) + " to=" + pointString(to));
        }
        @Override protected void worldLog(Entity target, Vec3d from, Vec3d to, String part, double nearest, ModelHitsBase.PoseAt p) {}
    };
}
