package acup.gunfeel;

import acup.gunfeel.guard.HeadShape;
import static acup.gunfeel.ModelHitZones.*;
import acup.gunfeel.ModelTurns.Turn;
import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PoseCheck;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

abstract class ModelHitsBase<L,E,P extends E> {
    static final Vec3d FALLBACK=new Vec3d(Double.NaN,Double.NaN,Double.NaN);
    static final int RANGE = 96, MAX_UPDATES = 16, INTERVAL = 2, MAX_SYNC_AGE = 5;
    record PoseAt(UUID entity, double x, double y, double z, float yaw, float bodyYaw, float yRot, int age, Object pose, float width, float height, long tick, List<ModelBox> boxes, List<Object> gear) {}
    private final Map<L, Map<Integer, PoseAt>> POSES = new WeakHashMap<>();
    private final Map<P, long[]> LIMITS = new WeakHashMap<>();
    private record ViewAt<L>(PoseAt pose,Vec3d rendered,Vec3d velocity,L level) {}
    private final Map<P,Map<Integer,ViewAt<L>>> VIEWS=new WeakHashMap<>();
    private record Contact(Vec3d point,Vec3d origin,double time) {}
    static class ShotContext<P> {
        final P player;
        final double travel;
        private final Map<UUID,List<Contact>> contacts=new HashMap<>();
        ShotContext(P player,double travel){this.player=player;this.travel=travel;}
    }
    private final ThreadLocal<ShotContext<P>> SHOOTER=new ThreadLocal<>();

    protected final P shooter() {var context=SHOOTER.get();return context==null?null:context.player;}

    final ShotContext<P> beginShot(E owner) {return beginProjectile(owner,0);}
    final ShotContext<P> beginProjectile(E owner,double travel) {
        var previous=SHOOTER.get();
        P player=player(owner);
        if(player!=null)SHOOTER.set(shotContext(player,travel));else SHOOTER.remove();
        return previous;
    }
    final void endShot(ShotContext<P> previous){if(previous==null)SHOOTER.remove();else SHOOTER.set(previous);}

    // which way the players' bodies are turned (BodyTurn): the server's thread
    private final Map<E,BodyTurn> PLAYERS=new WeakHashMap<>();

    /** a player's tick on the server is over; {@code mount}: the turn of the living one they sit on, NaN: none */
    final void walked(E player,float mount,boolean swings) {
        PLAYERS.computeIfAbsent(player,k->new BodyTurn(turnRules())).tick(x(player),z(player),yRot(player),mount,swings);
    }
    /** the stand's: from the start */
    final void forgetTurns() {
        PLAYERS.clear();
    }
    // the client's own is right, and its player may be taken for the server's: they are equal by their number
    final float bodyTurn(E target) {
        var turn=client(level(target))?null:PLAYERS.get(target);
        return turn==null?bodyYaw(target):turn.yaw();
    }

    /** the stand: ticks since the server's pose of {@code target} was caught, -1 for none */
    final long poseAge(E target) {
        var poses=POSES.get(level(target));var p=poses==null?null:poses.get(id(target));
        return p==null?-1:time(level(target))-p.tick();
    }

    /** the stand: where a shot of the running shooter finds the mob's model (its place moved on from the shooter's view) */
    final Vec3d standOrigin(E target) {
        return origin(target);
    }

    /**
     * the mob's last step, the way it goes on: none standing (its stored motion holds the game's leftover gravity), the
     * whole step walking (the stored one is after the ground's friction), its rise or fall in the air, its mount's way
     * riding; a jump of more than two blocks is a teleport, no way on
     */
    Vec3d moving(E target) {
        var step=position(target).subtract(oldX(target),oldY(target),oldZ(target));
        return step.lengthSqr()>4?Vec3d.ZERO:step;
    }

    private ViewAt<L> view(E target) {
        var context=SHOOTER.get();P player=context==null?null:context.player;
        var views=player==null?null:VIEWS.get(player);
        var view=views==null?null:views.get(id(target));
        return view!=null && level(player)==level(target) && view.level()==level(target) && compatible(target,view.pose())
                && time(level(target))-view.pose().tick()<=MAX_SYNC_AGE?view:null;
    }
    private PoseAt pose(E target,Map<Integer,PoseAt> poses) {
        var view=view(target);
        return view==null?(poses==null?null:poses.get(id(target))):view.pose();
    }
    private Vec3d origin(E target) {
        var view=view(target);
        // Отсчитываем движение от времени снимка, а не от порядка обхода сущностей.
        return view==null?position(target):view.rendered().add(view.velocity().scale(time(level(target))-view.pose().tick()));
    }
    private Vec3d impactOrigin(E target,Vec3d point){
        var contact=contact(target,point);
        return contact==null?origin(target):contact.origin();
    }
    final double contactTime(E target,Vec3d point){
        var contact=contact(target,point);return contact==null?Double.NaN:contact.time();
    }
    private Contact contact(E target,Vec3d point){
        var parent=parent(target);if(parent!=null)target=parent;
        var context=SHOOTER.get();var contacts=context==null?null:context.contacts.get(uuid(target));
        if(contacts!=null)for(int i=contacts.size()-1;i>=0;i--)if(contacts.get(i).point().distanceToSqr(point)<1e-10)return contacts.get(i);
        return null;
    }
    private double angle(E target,PoseAt pose) {
        return view(target)!=null?0:turnAngle(target,pose);
    }

    ModelHitsBase() {}

    // The hitbox of what is worn. Armor is caught as it is drawn, as geometry of its layer: Flywheel's armor draws
    // (".../armor/slots/<n>/draws/<n>/...") and, without Flywheel, the layer's model (MixinEquipmentLayerModel,
    // NtmMeshHits.ARMOR_SUFFIX); NTM's suits as their own meshes. That drawn armor is the hitbox: open where its
    // texture is clear (a helmet's face, a chestplate's forearms), leggings 0.4 and boots 0.9 pixels off the leg.
    // The parts under it do not grow as well, or the hitbox stands off the armor up to a pixel all round. A skull, a
    // dragon head or a block on the head grows the head (WornGear) unless it is caught as well: Flywheel draws it as
    // a layer (".../wornHead/draws/..."); without Flywheel, and a block always, it is not caught. The head and limb
    // zones grow with all of it (wornZones): a shot on a helmet is a shot in the head.
    private List<ModelBox> wornBoxes(E target,PoseAt p) {
        if(bodyOnly(target)) return p.boxes();
        return WornGear.boxes(p.boxes(),drawn(worn(target),p.boxes()));
    }
    // zones ModelHeads found on the bare model, grown with what is worn
    private List<HeadZone> wornZones(E target,PoseAt p,List<HeadZone> zones) {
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
        if(suitsOn() && worn.any() && living(target)) worn=unsuited(worn,ntmWorn(target),p.boxes());
        return worn.any()?WornGear.zones(zones,worn,WornGear.humanoid(p.boxes()),WornGear.split(p.boxes())):zones;
    }

    /**
     * Whose armour, caught as its layer's draws, is the part under it (armourZone): the bots always; every other mob
     * and a player with modelHitboxesSuits. Grown, a helmet's head zone reached a pixel past the neck into the
     * chestplate's collar (SECURITY, CMB, Schrabidium: 6 % of the shots on a husk's body taken for the head). Only on
     * a humanoid model: armourPartZone knows a person's parts, a horse's armoured legs would be its body.
     */
    boolean layered(E target,List<ModelBox> boxes) {
        return bodyOnly(target) || suitsOn() && WornGear.humanoid(boxes);
    }

    /**
     * A person drawn with an outer layer of the skin (a player, a mannequin, the bots): it stands off the part it
     * covers, out of the zones made of the parts themselves, and a shot that meets it is a shot on that part
     * (skinLayer). Another mob's hat (a witch's, a trader's) is what its own labels say.
     */
    private boolean skinned(E target,String type,List<ModelBox> boxes) {
        int colon=type.indexOf(':');
        if(!bodyOnly(target) && (colon<0 || !HitFilters.avatar(type.substring(0,colon),type.substring(colon+1)))) return false;
        for(var b:boxes) if(skinLayer(b.part())!=null) return true;
        return false;
    }

    final void receive(P observer, int packetEntity, UUID packetUuid, double px, double py, double pz, float yaw, List<ModelBox> boxes) {
        packetReceived();
        if (!enabled()) {
            logDisabled(observer,packetEntity);
            return;
        }
        long tick = time(level(observer));
        long[] rate = LIMITS.computeIfAbsent(observer, k -> new long[] {tick / INTERVAL, 0});
        if (rate[0] != tick / INTERVAL) { rate[0] = tick / INTERVAL; rate[1] = 0; }
        if (++rate[1] > MAX_UPDATES * 2) {
            logRateRejected(observer,rate,tick);
            return;
        }
        E target = entity(level(observer),packetEntity);
        GuardSettings guard = GuardSettings.get();
        // of itself a client may say anything: the others see it as well, and send it; the server builds the body itself
        // while none does (build). The host of its own world has nobody to deceive
        if (guard.on() && target == observer && !host(observer)) {
            refused(observer,target,"own");
            return;
        }
        if (!living(target) || !alive(target) || !uuid(target).equals(packetUuid)
                || distanceToSqr(observer,target) > RANGE * RANGE || !Double.isFinite(px) || !Double.isFinite(py)
                || !Double.isFinite(pz) || !Float.isFinite(yaw) || distanceToSqr(target,px,py,pz) > 16
                || boxes.isEmpty() || boxes.size() > maxBoxes()) {
            logTargetRejected(observer,target,packetEntity,packetUuid,px,py,pz,yaw,boxes);
            return;
        }
        double radius = radius(target);
        if (boxes.stream().anyMatch(b -> !b.valid(radius))) {
            logGeometryRejected(target,radius,boxes);
            return;
        }
        var filtered=filter(target,boxes);
        if(filtered.isEmpty()) return;
        var rendered = new Vec3d(px,py,pz);
        if (guard.on() && target != observer) {
            var whose = whose(target);
            String why = PoseCheck.problem(whose,filtered,yaw,guard.targetMargin());
            if (why != null) {
                refused(observer,target,why);
                return;
            }
            // drawn off all its places it is put back to the nearest, as near as the margin lets: the pose itself is good
            Vec3d stood = ClientHitsBase.SIGHT.stood(id(observer),ping(observer),id(target),level(target),whose.body(),rendered,now(),guard);
            double off = stood.distanceTo(rendered);
            if (off > guard.targetMargin()) {
                refused(observer,target,"place");
                rendered = stood.lerp(rendered,guard.targetMargin()/off);
            }
        }
        put(level(observer), target, yaw, filtered);
        var saved=POSES.get(level(observer)).get(id(target));
        var views=VIEWS.computeIfAbsent(observer,k->new HashMap<>());
        var previous=views.get(id(target));
        // how the mob moves on from the pose: from the last two poses when they are close, else its last step. Its stored
        // motion (as before) holds a standing mob's leftover gravity (-0.0784 a tick): kept between a crowd's poses, the
        // model sank up to 0.4 block in the 5 ticks a view lasts, and shots went over a standing bot's head
        var velocity=standOldVelocity()?oldVelocity(target):moving(target);
        if(previous!=null && compatible(target,previous.pose())) {
            long elapsed=tick-previous.pose().tick();
            if(elapsed>0 && elapsed<=MAX_SYNC_AGE) velocity=rendered.subtract(previous.rendered()).scale(1.0/elapsed);
            else if(standOldVelocity()) velocity=previous.velocity();
        }
        // no faster than it went: between two of its places a false way would lead off it
        if(guard.on()) {
            double most=ClientHitsBase.SIGHT.places.fastest(id(target))+guard.targetMargin();
            if(velocity.lengthSqr()>most*most) velocity=moving(target);
        }
        views.put(id(target),new ViewAt<>(saved,rendered,velocity,level(observer)));
        accepted(target, yaw, filtered);
        logAccepted(observer,target,boxes,tick,px,py,pz);
    }

    private void refused(P observer,E target,String why) {
        PoseCheck.count(why);
        logPoseRefused(observer,target,why);
    }

    final double radius(E target) {
        // Also bounds candidate lookup: no accepted cube extends beyond this distance from the entity origin.
        return Math.min(256, Math.max(16, Math.max(width(target), height(target)) * 4));
    }

    final void put(L level, E target, float yaw, List<ModelBox> boxes) {
        putAt(level, target, yaw, boxes, time(level));
    }

    // Явная отметка захвата также позволяет воспроизвести пропуск кадров в серверном стенде.
    final void putAt(L level, E target, float yaw, List<ModelBox> boxes, long tick) {
        Map<Integer, PoseAt> poses = POSES.computeIfAbsent(level, k -> new HashMap<>());
        poses.put(id(target), new PoseAt(uuid(target), x(target),y(target),z(target), yaw, bodyYaw(target), yRot(target), age(target), posture(target),
                width(target), height(target), tick, List.copyOf(boxes), gear(target)));
    }

    // Пропуск рендера не меняет модель сущности. Следим за корнем раз в игровой тик,
    // не запуская рендерер или анимацию, и удаляем только действительно несовместимые позы.
    final void tick(L level) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        if (poses == null) return;
        if (!enabled()) { clear(level); return; }
        var it = poses.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            PoseAt p = entry.getValue();
            E target = entity(level,entry.getKey());
            if (!compatible(target, p)) {
                it.remove();
            } else if (!(Double.compare(p.x(),x(target))==0 && Double.compare(p.y(),y(target))==0 && Double.compare(p.z(),z(target))==0)) {
                entry.setValue(new PoseAt(p.entity(), x(target),y(target),z(target), p.yaw(), p.bodyYaw(), p.yRot(), p.age(), p.pose(),
                        p.width(), p.height(), p.tick(), p.boxes(), p.gear()));
            }
        }
        for(var observer:VIEWS.entrySet()) {
            observer.getValue().entrySet().removeIf(entry->{
                var v=entry.getValue();
                if(v.level()!=level)return false;
                var target=entity(level,entry.getKey());
                if(level(observer.getKey())!=level || !compatible(target,v.pose())
                        || time(level)-v.pose().tick()>MAX_SYNC_AGE)return true;
                var p=v.pose();
                entry.setValue(new ViewAt<>(new PoseAt(p.entity(),x(target),y(target),z(target),p.yaw(),p.bodyYaw(),p.yRot(),p.age(),p.pose(),
                        p.width(),p.height(),p.tick(),p.boxes(),p.gear()),v.rendered(),v.velocity(),level));
                return false;
            });
        }
    }

    /** the bodies the server built (build), by the entity: the very lists kept as its pose, so a client's pose is told from them */
    private final Map<L, Map<Integer, List<ModelBox>>> BUILT = new WeakHashMap<>();

    /** a body of the server's own for this entity, for the tick: unless a client's pose of it is fresh */
    final void build(L level, E target, float yaw, java.util.function.Supplier<List<ModelBox>> boxes) {
        if (!enabled()) return;
        Map<Integer, List<ModelBox>> built = BUILT.computeIfAbsent(level, k -> new HashMap<>());
        Map<Integer, PoseAt> poses = POSES.get(level);
        PoseAt p = poses == null ? null : poses.get(id(target));
        if (p != null && p.boxes() != built.get(id(target)) && compatible(target, p) && time(level) - p.tick() <= MAX_SYNC_AGE) {
            built.remove(id(target));
            return;
        }
        put(level, target, yaw, boxes.get());
        built.put(id(target), POSES.get(level).get(id(target)).boxes());
    }

    /** the server builds no bodies now: those kept go */
    final void unbuild(L level) {
        Map<Integer, List<ModelBox>> built = BUILT.remove(level);
        Map<Integer, PoseAt> poses = POSES.get(level);
        if (built != null && poses != null) poses.entrySet().removeIf(e -> e.getValue().boxes() == built.get(e.getKey()));
    }

    /** the game tick the pose kept for this entity was caught, or Long.MIN_VALUE: none */
    final long caught(L level, E target) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        PoseAt p = poses == null ? null : poses.get(id(target));
        return p == null ? Long.MIN_VALUE : p.tick();
    }

    /** drops the pose kept for this entity if it is the one caught at this tick (a server's own: AiLean) */
    final void forget(L level, E target, long tick) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        PoseAt p = poses == null ? null : poses.get(id(target));
        if (p != null && p.tick() == tick) poses.remove(id(target));
    }

    final void clear(L level) {
        POSES.remove(level);
        BUILT.remove(level);
        STAND.remove(level);
        VIEWS.values().forEach(views->views.values().removeIf(v->v.level()==level));
    }

    final List<E> candidates(L level, E except, List<E> original, Object area,
            java.util.function.Predicate<E> filter) {
        Map<Integer, PoseAt> poses = POSES.get(level);
        if (poses == null || !enabled()) return original;
        List<E> out = new ArrayList<>(original);
        for (var entry : poses.entrySet()) {
            E target = entity(level,entry.getKey());
            if(!compatible(target,entry.getValue()) || target==except || !intersects(target,radius(target),area)) continue;
            if(dragon(target))
                for(var part:dragonParts(target)) if(part!=except && filter.test(part) && !out.contains(part)) out.add(part);
            for(var part:parts(target))
                if(part!=null && part!=except && filter.test(part) && !out.contains(part)) out.add(part);
            if(filter.test(target) && !out.contains(target)) out.add(target);
        }
        return out;
    }

    // No data, teleport, changed size/posture: keep the original hitbox. An available model missed by the
    // ray is a real miss, never replaced with a hit on the enclosing entity AABB.
    private boolean usable(E target, PoseAt p) {
        return enabled() && compatible(target, p);
    }

    private boolean compatible(E target, PoseAt p) {
        return target != null && alive(target) && p != null && p.entity().equals(uuid(target))
                && distanceToSqr(target,p.x(),p.y(),p.z()) <= 16 && p.pose() == posture(target)
                && p.width() == width(target) && p.height() == height(target) && p.gear().equals(gear(target));
    }

    // F3+B получает ровно ту же позу и те же проверки актуальности, что пересечение луча.
    final boolean hasPose(E target) {
        if(!living(target)) return false;
        var poses=POSES.get(level(target));
        return poses!=null && usable(target,poses.get(id(target)));
    }
    final ModelHeads.Hit head(E target,Vec3d point) {
        if(!enabled()) return new ModelHeads.Hit(false,false,"disabled","точные хитбоксы отключены",0);
        var parent=parent(target);E root=parent==null?target:parent;
        if(!living(root) || point==null) return new ModelHeads.Hit(true,false,"unknown","нет живой цели или точки",0);
        String type=key(root);
        if(ModelHeads.noHead(type)) return new ModelHeads.Hit(true,false,"dataset","размечено без головы",1);
        var poses=POSES.get(level(root));var pose=pose(root,poses);
        if(!usable(root,pose)) return heightHead(root,point);
        var resolved=ModelHeads.resolve(type,pose.boxes(),pose.yaw());
        if(resolved.source().equals("height")) return heightHead(root,point);
        double angle=angle(root,pose);
        var local=unturn(point.subtract(impactOrigin(root,point)),angle);
        var piece=layered(root,pose.boxes())?armourZone(pose.boxes(),local.x(),local.y(),local.z()):null;
        if(piece!=null) return new ModelHeads.Hit(true,piece==Zone.HEAD,resolved.source(),"броня: часть под ней",resolved.confidence());
        boolean skin=skinned(root,type,pose.boxes());
        if((helmetsOn() || suitsOn() || skin) && !resolved.zones().isEmpty()) {
            var on=partAt(pose.boxes(),local.x(),local.y(),local.z());
            if(on!=null) {
                var worn=ntmWorn(root);
                if(helmetsOn() && helmet(worn[0],on.part())) return new ModelHeads.Hit(true,true,resolved.source(),"шлем",resolved.confidence());
                // a suit's piece not on the head: not the head, whatever zone it reaches into
                var suit=suitsOn()?suitPiece(worn,on.part()):null;
                if(suit!=null && suit!=Zone.HEAD) return new ModelHeads.Hit(true,false,resolved.source(),"костюм: часть под ним",resolved.confidence());
                var under=skin?skinLayer(on.part()):null;
                if(under!=null) return new ModelHeads.Hit(true,under==Zone.HEAD,resolved.source(),"слой скина: часть под ним",resolved.confidence());
            }
        }
        boolean head=HeadZone.contains(wornZones(root,pose,resolved.zones()),local.x(),local.y(),local.z());
        return new ModelHeads.Hit(true,head,resolved.source(),resolved.reason(),resolved.confidence());
    }
    /** the head and the limbs of {@code target} as they are now, by which the server checks a hit said to be on the head */
    final HeadShape headShape(E target) {
        // off, or a part of a mob (the dragon's), whose places are not kept: its client's word stands
        if(!enabled() || !living(target) || parent(target)!=null) return null;
        String type=key(target);
        boolean none=ModelHeads.noHead(type);
        var pose=pose(target,POSES.get(level(target)));
        boolean high=!none && (!usable(target,pose) || ModelHeads.resolve(type,pose.boxes(),pose.yaw()).source().equals("height"));
        var heads=none || high?List.<HeadZone>of():headZones(target);
        // as heightHead has it
        double from=y(target)+2*eyeHeight(target)-height(target);
        var limbs=limbEligible(target)?standLimbZones(target):List.<HeadZone>of();
        return new HeadShape() {
            @Override public double off(Vec3d p) {
                if(high) return Math.max(0,from-p.y());
                double least=Double.POSITIVE_INFINITY;
                for(var zone:heads) least=Math.min(least,zone.off(p));
                return least;
            }
            // a hit lies on the limb's very side
            @Override public boolean limb(Vec3d p) {
                for(var zone:limbs) if(zone.off(p)<0.02) return true;
                return false;
            }
        };
    }
    private ModelHeads.Hit heightHead(E living,Vec3d point) {
        double margin=height(living)-eyeHeight(living);
        return new ModelHeads.Hit(true,alive(living) && point.y()>impactOrigin(living,point).y()+height(living)-margin*2,
                "height","высотная зона NTM с прежним допуском",0F);
    }
    final boolean limb(E target,Vec3d point) {
        if(!enabled() || point==null) return false;
        var parent=parent(target);E root=parent==null?target:parent;
        if(!living(root) || !limbEligible(root)) return false;
        var poses=POSES.get(level(root));var pose=pose(root,poses);
        if(!usable(root,pose)) return false;
        double angle=angle(root,pose);
        var local=unturn(point.subtract(impactOrigin(root,point)),angle);
        var piece=layered(root,pose.boxes())?armourZone(pose.boxes(),local.x(),local.y(),local.z()):null;
        if(piece!=null) return piece==Zone.LIMB;
        String type=key(root);
        if(skinned(root,type,pose.boxes())) {
            var on=partAt(pose.boxes(),local.x(),local.y(),local.z());
            var under=on==null?null:skinLayer(on.part());
            if(under!=null) return under==Zone.LIMB;
        }
        var limbs=ModelHeads.limbs(type,pose.boxes(),pose.yaw()).zones();
        // a suit's piece: the part it covers (a mob with limbs only)
        var worn=suitsOn() && !limbs.isEmpty()?ntmWorn(root):NONE_WORN;
        if(worn!=NONE_WORN) {
            var on=partAt(pose.boxes(),local.x(),local.y(),local.z());
            var suit=on==null?null:suitPiece(worn,on.part());
            if(suit!=null) return suit==Zone.LIMB;
        }
        return HeadZone.contains(wornZones(root,pose,limbs),local.x(),local.y(),local.z());
    }
    /** a point on a limb ({@link #limb}) is on a leg, not an arm; false where there is no pose */
    final boolean leg(E target,Vec3d point) {
        if(!enabled() || point==null) return false;
        var parent=parent(target);E root=parent==null?target:parent;
        if(!living(root)) return false;
        var pose=pose(root,POSES.get(level(root)));
        if(!usable(root,pose)) return false;
        var local=unturn(point.subtract(impactOrigin(root,point)),angle(root,pose));
        return ModelHitZones.leg(pose.boxes(),local.x(),local.y(),local.z());
    }
    final List<HeadZone> headZones(E target) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose) || !living(target)) return List.of();
        String type=key(target);
        var resolved=ModelHeads.resolve(type,pose.boxes(),pose.yaw());
        double angle=turnAngle(target,pose);
        var out=new ArrayList<HeadZone>();
        for(var zone:wornZones(target,pose,resolved.zones())) out.add(world(zone,angle,x(target),y(target),z(target)));
        // a helmet is the head (head()): F3+B shows it as the head, not as the body
        if(helmetsOn() && !resolved.zones().isEmpty()) {
            boolean headWorn=ntmWorn(target)[0];
            for(var b:pose.boxes()) if(helmet(headWorn,b.part())) out.add(world(new HeadZone(b,List.of()),angle,x(target),y(target),z(target)));
        }
        return List.copyOf(out);
    }
    /** the stand (BotStand): the limb zones in the world, as limb() takes them (grown with what is worn) */
    final List<HeadZone> standLimbZones(E target) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose) || !living(target)) return List.of();
        var zones=wornZones(target,pose,ModelHeads.limbs(key(target),pose.boxes(),pose.yaw()).zones());
        double angle=turnAngle(target,pose);
        var out=new ArrayList<HeadZone>();
        for(var zone:zones) out.add(world(zone,angle,x(target),y(target),z(target)));
        return List.copyOf(out);
    }
    // Зона в мир: коробка, плоскости и кубы (pieces) — одним поворотом на angle и сдвигом в position.
    static HeadZone world(HeadZone zone,double angle,double x,double y,double z) {
        double cos=Math.cos(-angle),sin=Math.sin(-angle);var box=zone.box();
        return HeadZone.local(ModelTurns.world(box,cos,sin,x,y,z),zone.planes().stream().map(p->HeadZone.localPlane(box,p)).toList(),zone.pieces().stream().map(b->ModelTurns.world(b,cos,sin,x,y,z)).toList());
    }
    // Стенд и взрыв по частям (BlastParts): части позы в мире (без надетого, как worldBoxes) и размечена ли каждая головой и конечностью — сама
    // коробка зоны или куб коробки вокруг кубов части (HeadZone.pieces). По самой коробке, не по имени: у части
    // одного имени размечены бывают не все коробки (camel_husk: root/body/head трижды, зоны у двух).
    interface StandPart {
        ModelBox box();
        boolean head();
        boolean limb();
    }
    private record Part(ModelBox box,boolean head,boolean limb) implements StandPart {}
    protected StandPart standPart(ModelBox box,boolean head,boolean limb) {return new Part(box,head,limb);}
    final List<StandPart> standParts(E target) {
        var at=standPose(target);
        if(at==null) return List.of();
        var out=new ArrayList<StandPart>(at.parts().size());
        for(var part:at.parts()) out.add(standPart(at.world(part.box()),part.head(),part.limb()));
        return List.copyOf(out);
    }
    // The parts of a mob's pose in the model's frame with their head and limb marks (ModelHeads finds them slowly), kept
    // while its boxes and turn are the same: a client sends a mob's new pose every dozen ticks or so in a crowd, a
    // leaning bot puts the same boxes each tick, the mob moves and turns every tick. memo: what a caller works out of the
    // parts once per pose (BlastParts: which count and their shares).
    static class StandCache<S extends StandPart> {
        final List<ModelBox> boxes;final float yaw;final boolean sheared;final List<S> parts;
        volatile Object memo;
        StandCache(List<ModelBox> boxes,float yaw,boolean sheared,List<S> parts) {this.boxes=boxes;this.yaw=yaw;this.sheared=sheared;this.parts=parts;}
        boolean samePose(PoseAt p,boolean sheared) {
            return this.sheared==sheared && Float.compare(yaw,p.yaw())==0 && (boxes==p.boxes() || boxes.equals(p.boxes()));
        }
    }
    // a pose's parts and the turn and place that put them in the world now
    record StandPose(StandCache<? extends StandPart> cache,double cos,double sin,double x,double y,double z) {
        List<? extends StandPart> parts() {return cache.parts;}
        ModelBox world(ModelBox box) {return ModelTurns.world(box,cos,sin,x,y,z);}
    }
    private final Map<L,Map<Integer,StandCache<? extends StandPart>>> STAND=new WeakHashMap<>();
    protected StandCache<? extends StandPart> standCache(List<ModelBox> boxes,float yaw,boolean sheared,List<StandPart> parts) {
        return new StandCache<>(boxes,yaw,sheared,parts);
    }
    interface StandFactory<E,S> {
        S make(StandCache<? extends StandPart> cache,double cos,double sin,E target,double x,double y,double z);
    }
    final StandPose standPose(E target) {
        return standPose(target,(cache,cos,sin,e,x,y,z)->new StandPose(cache,cos,sin,x,y,z));
    }
    final <S> S standPose(E target,StandFactory<E,S> factory) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose) || !living(target)) return null;
        boolean sheared=!client(level(target)) && sheared(target);
        var cached=STAND.computeIfAbsent(level(target),l->new HashMap<>());
        var cache=cached.get(id(target));
        if(cache==null || !cache.samePose(pose,sheared)) {
            String type=key(target);
            var heads=ModelHeads.resolve(type,pose.boxes(),pose.yaw()).zones();
            var limbs=limbEligible(target)?ModelHeads.limbs(type,pose.boxes(),pose.yaw()).zones():List.<HeadZone>of();
            var parts=new ArrayList<StandPart>(pose.boxes().size());
            for(var box:pose.boxes()) {
                if(!client(level(target)) && !visible(target,box)) continue;
                parts.add(standPart(box,zoned(heads,box),zoned(limbs,box)));
            }
            // the ids of mobs gone stay behind: let the map go now and then
            if(cached.size()>4096) cached.clear();
            cache=standCache(pose.boxes(),pose.yaw(),sheared,List.copyOf(parts));
            cached.put(id(target),cache);
        }
        double angle=turnAngle(target,pose);
        return factory.make(cache,Math.cos(-angle),Math.sin(-angle),target,x(target),y(target),z(target));
    }
    private boolean zoned(List<HeadZone> zones,ModelBox box) {
        for(var zone:zones) if(zone.box().equals(box) || zone.pieces().contains(box)) return true;
        return false;
    }
    final ModelHeads.Resolution headResolution(E target) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose)) return new ModelHeads.Resolution(List.of(),"unknown","нет совместимой позы модели",0,0);
        String type=key(target);
        return ModelHeads.resolve(type,pose.boxes(),pose.yaw());
    }
    final List<Vec3d[]> outlines(E target) {
        return ModelContours.edges(worldBoxes(target));
    }

    // Стенд: привязка конечностей по той же позе, что у headResolution.
    final ModelHeads.Resolution limbResolution(E target) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose)) return new ModelHeads.Resolution(List.of(),"unknown","нет совместимой позы модели",0,0);
        return ModelHeads.limbs(key(target),pose.boxes(),pose.yaw());
    }
    // Стенд: части позы в кадре, где HeadProfiles.bind сравнивает их с разметкой (центр повёрнут на yaw позы),
    // и вершины сетки части в том же кадре.
    interface ProfilePart {
        HeadProfiles.Ref ref();
        List<Vec3d> vertices();
    }
    private record Profile(HeadProfiles.Ref ref,List<Vec3d> vertices) implements ProfilePart {}
    protected ProfilePart profilePart(HeadProfiles.Ref ref,List<Vec3d> vertices) {return new Profile(ref,vertices);}
    final List<ProfilePart> profileParts(E target) {
        var poses=POSES.get(level(target));var pose=poses==null?null:poses.get(id(target));
        if(!usable(target,pose)) return List.of();
        double a=Math.toRadians(pose.yaw()),cos=Math.cos(a),sin=Math.sin(a);
        java.util.function.UnaryOperator<Vec3d> turn=c->new Vec3d(cos*c.x()+sin*c.z(),c.y(),-sin*c.x()+cos*c.z());
        return pose.boxes().stream().map(b->{
            var data=HeadLabelGeometry.triangles(b);var vertices=new java.util.LinkedHashSet<Vec3d>();
            for(int at=0;at<data.length;at+=3) {
                var v=turn.apply(ModelContours.point(b,data[at],data[at+1],data[at+2]));
                vertices.add(new Vec3d(Math.round(v.x()*1e4)/1e4,Math.round(v.y()*1e4)/1e4,Math.round(v.z()*1e4)/1e4));
            }
            return profilePart(new HeadProfiles.Ref(b.part(),HeadProfiles.size(b),HeadProfiles.shape(b),turn.apply(ModelContours.point(b,.5,.5,.5)),-1),List.copyOf(vertices));
        }).toList();
    }
    final List<ModelBox> worldBoxes(E target) {
        Map<Integer, PoseAt> poses = POSES.get(level(target));
        PoseAt p = poses == null ? null : poses.get(id(target));
        if (!usable(target, p) || !living(target)) return List.of();
        double angle = turnAngle(target, p);
        List<ModelBox> out = new ArrayList<>(p.boxes().size());
        double cos=Math.cos(-angle),sin=Math.sin(-angle);
        for (ModelBox box : wornBoxes(target,p)) {
            if(!client(level(target)) && !visible(target,box)) continue;
            out.add(ModelTurns.world(box,cos,sin,x(target),y(target),z(target)));
        }
        return out;
    }

    /** Vec3.equals on the two points: each coordinate by Double.compare (NaN is itself, 0.0 is not -0.0). */
    static boolean same(Vec3d a, Vec3d b) {
        return Double.compare(a.x(),b.x())==0 && Double.compare(a.y(),b.y())==0 && Double.compare(a.z(),b.z())==0;
    }

    final Vec3d clip(E target, Vec3d from, Vec3d to) {
        E dragonPart=dragonPart(target)?target:null;
        var parent=parent(target);
        E root=dragonPart!=null?dragonParent(dragonPart):parent!=null?parent:target;
        Map<Integer, PoseAt> poses = POSES.get(level(target));
        PoseAt p = root==null ? null : pose(root,poses);
        boolean fresh = usable(root, p);
        if (!fresh || !living(root)) {
            if (!same(from,to)) logFallback(target,p,from,to);
            return FALLBACK;
        }
        Vec3d segmentFrom=from,segmentTo=to;
        if(parent!=null && dragonPart==null) {
            // Не расширяем область части на 0.3 вместе с AABB снаряда.
            // Часть сохраняет свой урон, но её невидимая коробка сама по себе
            // больше не является поверхностью попадания.
            var carrier=region(target,origin(root).subtract(x(root),y(root),z(root)));
            if(carrier==null) return null;
            double[] span=carrier.carrierSpan(from.x(),from.y(),from.z(),to.x(),to.y(),to.z());
            if(span==null) return null;
            segmentFrom=from.lerp(to,span[0]); segmentTo=from.lerp(to,span[1]);
        }
        double angle = angle(root,p);
        Vec3d rootOrigin=origin(root);
        var context=SHOOTER.get();var view=view(root);
        double duration=context==null || context.travel<=0 || same(from,to)?0:Math.min(1,from.distanceTo(to)/context.travel);
        Vec3d motion=view==null?Vec3d.ZERO:view.velocity().scale(duration);
        double length=from.distanceTo(to);
        double first=length<=1e-12?0:from.distanceTo(segmentFrom)/length,last=length<=1e-12?0:from.distanceTo(segmentTo)/length;
        Vec3d a = unturn(segmentFrom.subtract(rootOrigin.add(motion.scale(first))), angle),
                b = unturn(segmentTo.subtract(rootOrigin.add(motion.scale(last))), angle);
        double nearest = Double.POSITIVE_INFINITY;
        String part = "";
        for (ModelBox box : wornBoxes(root,p)) {
            if(!client(level(target)) && !visible(root,box)) continue;
            if(dragonPart!=null) {
                var center=unturn(ModelContours.point(box,.5,.5,.5),-angle).add(x(root),y(root),z(root));
                if(!dragonBelongs(dragonPart,box,center)) continue;
            }
            double t = box.clip(a.x(), a.y(), a.z(), b.x(), b.y(), b.z());
            if (t >= 0 && t < nearest) { nearest = t; part = box.part(); }
        }
        if (!same(from,to)) logClip(target,p,nearest,part,rootOrigin,root,from,to);
        worldLog(target,from,to,part,nearest,p);
        if(!Double.isFinite(nearest))return null;
        Vec3d point=segmentFrom.lerp(segmentTo,nearest);
        if(context!=null){
            double time=first+(last-first)*nearest;
            var contacts=context.contacts.computeIfAbsent(uuid(root),k->new ArrayList<>());
            if(contacts.size()<32)contacts.add(new Contact(point,rootOrigin.add(motion.scale(time)),duration*time));
        }
        return point;
    }

    // How far the drawn model has turned since the pose was caught, in the body's terms.
    double turnAngle(E target, PoseAt p) {
        return turnAngle(target, p.yaw(), p.bodyYaw(), p.yRot(), p.age());
    }
    // yaw: the turn the pose was drawn at (the client's body; the drawn yRot for YAW, YAW_BACK, takenYaw); bodyYaw, yRot,
    // age: this side's when the pose came in.
    // age is the mob's tickCount, which RenderUFO spins by; the client's game time jumps with the server's time packets.
    double turnAngle(E target, float yaw, float bodyYaw, float yRot, int age) {
        return ModelTurns.turnAngle(turn(target), client(level(target)), bodyTurn(target), yRot(target),
                age(target), yaw, bodyYaw, yRot, age);
    }
    static Vec3d unturn(Vec3d p, double angle) {
        return unturn(p, Math.cos(angle), Math.sin(angle));
    }
    // Для многих частей одной позы cos и sin считаются один раз.
    static Vec3d unturn(Vec3d p, double cos, double sin) {
        return new Vec3d(ModelTurns.unturnX(p.x(), p.z(), cos, sin), p.y(), ModelTurns.unturnZ(p.x(), p.z(), cos, sin));
    }

    /** the one whose game the server is: a single player, the host of a world open to the network */
    protected boolean host(P observer) {return false;}
    protected abstract P player(E owner);
    protected ShotContext<P> shotContext(P player,double travel) {return new ShotContext<>(player,travel);}
    protected abstract L level(E target);
    protected abstract E entity(L level,int id);
    protected abstract long time(L level);
    protected abstract boolean client(L level);
    protected abstract int id(E target);
    protected abstract UUID uuid(E target);
    protected abstract boolean alive(E target);
    protected abstract boolean living(E target);
    protected abstract double x(E target);
    protected abstract double y(E target);
    protected abstract double z(E target);
    protected abstract double oldX(E target);
    protected abstract double oldY(E target);
    protected abstract double oldZ(E target);
    protected abstract float bodyYaw(E target);
    /** how this version turns a player's body */
    protected BodyTurn.Rules turnRules() {return BodyTurn.Rules.NOW;}
    protected abstract float yRot(E target);
    protected abstract int age(E target);
    protected abstract Object posture(E target);
    protected abstract float width(E target);
    protected abstract float height(E target);
    protected abstract float eyeHeight(E target);
    protected abstract List<Object> gear(E target);
    protected abstract WornGear.Worn worn(E target);
    protected abstract boolean[] ntmWorn(E target);
    protected abstract boolean bodyOnly(E target);
    protected abstract String key(E target);
    protected abstract boolean limbEligible(E target);
    protected abstract boolean visible(E target,ModelBox box);
    protected abstract boolean sheared(E target);
    protected abstract List<ModelBox> filter(E target,List<ModelBox> boxes);
    protected abstract E parent(E target);
    protected abstract E[] parts(E target);
    protected abstract boolean dragon(E target);
    protected abstract E[] dragonParts(E target);
    protected abstract boolean dragonPart(E target);
    protected abstract E dragonParent(E target);
    protected abstract boolean dragonBelongs(E part,ModelBox box,Vec3d center);
    protected abstract boolean intersects(E target,double radius,Object area);
    protected abstract ModelBox region(E target,Vec3d offset);
    protected abstract Turn turn(E target);
    protected abstract boolean enabled();
    protected abstract boolean standOldVelocity();
    protected abstract Vec3d oldVelocity(E target);
    protected abstract int maxBoxes();
    protected abstract void packetReceived();
    protected abstract void logDisabled(P observer,int packetEntity);
    protected abstract void logRateRejected(P observer,long[] rate,long tick);
    protected abstract void logTargetRejected(P observer,E target,int packetEntity,UUID packetUuid,
            double x,double y,double z,float yaw,List<ModelBox> boxes);
    protected abstract PoseCheck.Whose whose(E target);
    protected abstract int ping(P player);
    /** the computer's time, ms */
    protected abstract long now();
    protected abstract void logPoseRefused(P observer,E target,String why);
    protected abstract void logGeometryRejected(E target,double radius,List<ModelBox> boxes);
    protected abstract void accepted(E target,float yaw,List<ModelBox> filtered);
    protected abstract void logAccepted(P observer,E target,List<ModelBox> boxes,long tick,double x,double y,double z);
    protected abstract void logFallback(E target,PoseAt p,Vec3d from,Vec3d to);
    protected abstract void logClip(E target,PoseAt p,double nearest,String part,Vec3d origin,E root,Vec3d from,Vec3d to);
    protected abstract void worldLog(E target,Vec3d from,Vec3d to,String part,double nearest,PoseAt p);

    private Vec3d position(E target) {return new Vec3d(x(target),y(target),z(target));}
    private double distanceToSqr(E target,double x,double y,double z) {
        double dx=x-x(target),dy=y-y(target),dz=z-z(target);
        return dx*dx+dy*dy+dz*dz;
    }
    protected abstract double distanceToSqr(E from,E to);

    static ModelBox region(double x,double y,double z,double width,double height,double depth) {
        return new ModelBox("part_region",x,y,z,width,0,0,0,height,0,0,0,depth);
    }
}
