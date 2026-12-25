package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import acup.gunfeel.NtmApi;
import acup.gunfeel.EntityBody;
import acup.gunfeel.LevelEntities;
import acup.gunfeel.Prone;
import acup.gunfeel.CoreServices;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.mixin.mc.EntityAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

/**
 * The AI check's entities for core (EntityView, Body: 26.2's LevelEntities, EntityBody), against the game's own
 * getters on live entities: an NTM test dummy (a mob, on a team), an armour stand (living, no mob) and an arrow (not
 * living), on a floor of their own. Every Body method is the entity's getter, standing and again the same tick after
 * it is moved, turned, crouched and pushed; one Body an entity, its number its own; near is getEntitiesOfClass, in its
 * order, nothing cut; the living-only ones throw on the arrow. Then the stand is removed with its Body held (gone by
 * its number, the Body read as left) and the dummy goes to the nether (its old Body removed, the one there another).
 */
final class AiCheckEntityView {
    static final int X = -200, Z = -200, SETTLE = 10;
    static final String TEAM = "armsai_entityview";

    private final AiCheck check;
    private final ServerLevel level;
    private final int y;
    private int t = -1;
    private Mob dummy;
    private LivingEntity stand;
    private Projectile arrow;
    /** two more dummies in the river: one where it is deep (its eyes under), one on the ford (to the waist) */
    private Mob deep, ford;
    private final List<String> wrong = new ArrayList<>();

    AiCheckEntityView(AiCheck check, ServerLevel level, int y) {
        this.check = check;
        this.level = level;
        this.y = y;
    }

    /**
     * Body's villager, ownerReferenced and customNamed (U2-U4) against the game's own tests they stand for, on one of
     * each entity type of the registry (NTM's among them) the game makes outside a level's spawn: as made, given a name,
     * and (a tamable one) given an owner by id; those it cannot make are counted.
     */
    private void entityKinds() {
        int types = 0, made = 0, skipped = 0, states = 0, wrong = 0, villagers = 0, owned = 0;
        String first = "";
        List<String> left = new ArrayList<>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            types++;
            Entity e;
            try {
                e = type.create(level, EntitySpawnReason.COMMAND);
            } catch (RuntimeException | LinkageError x) {
                e = null;
            }
            if (e == null) {
                skipped++;
                left.add(String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(type)));
                continue;
            }
            made++;
            for (int k = 0; k < 3; k++) {
                if (k == 1) e.setCustomName(net.minecraft.network.chat.Component.literal("kind"));
                if (k == 2) {
                    if (!(e instanceof net.minecraft.world.entity.TamableAnimal t)) break;
                    t.setOwnerReference(net.minecraft.world.entity.EntityReference.of(java.util.UUID.randomUUID()));
                }
                acup.gunfeel.host.Body b = acup.gunfeel.EntityBody.of(e);
                boolean v = e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager,
                        o = e instanceof net.minecraft.world.entity.OwnableEntity oe && oe.getOwnerReference() != null, n = e.hasCustomName();
                states++;
                if (v) villagers++;
                if (o) owned++;
                if (b.villager() != v || b.ownerReferenced() != o || b.customNamed() != n) {
                    if (wrong++ == 0) first = BuiltInRegistries.ENTITY_TYPE.getKey(type) + " " + k;
                }
            }
            e.discard();
        }
        check.out(String.format(Locale.ROOT, "     entityview: Body's villager/ownerReferenced/customNamed on %d entity types: %d made (%d left out: not made so, %s), %d states, %d villagers, %d with an owner, %d differ%s",
                types, made, skipped, left, states, villagers, owned, wrong, wrong > 0 ? " (first " + first + ")" : ""));
        check.check("entityview: Body's villager, ownerReferenced, customNamed as the game's instanceof AbstractVillager, getOwnerReference, hasCustomName on every entity type made",
                wrong == 0 && made > 100 && villagers > 0 && owned > 0);
    }

    /**
     * A side's throw at a slit through AiBunker.step (core's AiBunkerBase), the cases the stands' bunkers seldom take, each
     * by what is seen of it: a whole throw (out, a grenade thrown, back, ended at its burst, none again too soon); none
     * thrown with one of its side where it would burst (the tries out) or come there by the time it is out (unsafe); too
     * long out; too long on its way; the foe gone; the thrower gone to another side; a slit too far.
     */
    private void bunkerThrows() {
        int sx = X + 20, sy = y + 60, sz = Z;
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap rooms = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        rooms.defaultReturnValue(AiRooms.OUTSIDE);
        for (int z = sz; z <= sz + 12; z++)
            for (int x = sx + 2; x < sx + 10; x++) rooms.put(BlockPos.asLong(x, sy, z), 0);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1}, new long[] {0}, new AiRooms.Way[0], false, rooms, new byte[1], new long[0], new long[0],
                new AiRooms.Window[] {new AiRooms.Window(BlockPos.asLong(sx + 10, sy + 1, sz + 5), 2, 0, false)});
        var dummy = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy"));
        Mob tm = (Mob) dummy.create(level, EntitySpawnReason.COMMAND), mate = (Mob) dummy.create(level, EntitySpawnReason.COMMAND);
        tm.setPos(sx + 16.5, sy, sz + 1.5);
        mate.setPos(sx - 30.5, sy, sz + 1.5);
        for (Mob m : new Mob[] {tm, mate}) {
            m.setNoGravity(true);
            level.addFreshEntity(m);
            AiTeams.join(level, m, "throws_a");
        }
        AiBot tb = AiBots.attach(tm, AiProfile.SOLDIER), mb = AiBots.attach(mate, AiProfile.SOLDIER);
        AiSoldier ts = new AiSoldier();
        tb.brain = ts;
        tb.grenades = 9;
        TargetMemory.Contact foe = new TargetMemory.Contact(-911);
        foe.state = TargetMemory.State.VISIBLE;
        foe.x = sx + 6.5;
        foe.y = sy;
        foe.z = sz + 5.5;
        tb.memory.contacts().add(foe);
        long foeCell = BlockPos.asLong(sx + 6, sy, sz + 5);
        long now = level.getGameTime();
        // its ticks to begin: each tenth by its id
        long t0 = now + 10 - Math.floorMod(now + tm.getId(), 10);
        AiBunkerBase.PerLevelBase l = AiBunkerBase.of(level);
        String side = AiSquads.team(tb);
        java.util.function.LongConsumer known = tick -> l.plans.put(foeCell, new Object[] {tick, plan});
        java.util.function.LongPredicate step = tick -> AiBunker.step(ts, tb, level, tick);
        java.util.function.Supplier<AiBunkerBase.Op> op = () -> l.ops.get(side);
        java.util.function.LongConsumer stand = cell -> tm.setPos(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell), BlockPos.getZ(cell) + 0.5);
        // grenades on for it (the stage has them off), as they were after
        boolean grenades = AiGrenades.on;
        AiGrenades.on = true;
        try {
            // a whole throw
            known.accept(t0);
            step.test(t0);
            AiBunkerBase.Op o = op.get();
            int had = tb.grenades;
            boolean out = false, thrown = false, back = false, ended = false, holds = false, runs = false;
            if (o != null) {
                stand.accept(o.side);
                AiGrenadesBase.mayPlan(level, t0 + 5);
                step.test(t0 + 5);
                step.test(t0 + 6);
                step.test(t0 + 10);
                out = o.phase == AiBunkerBase.OUT;
                step.test(t0 + 11);
                stand.accept(o.slit.front());
                step.test(t0 + 12);
                Entity g = level.getEntity(o.fragId);
                thrown = o.phase == AiBunkerBase.WAIT && g != null && tb.grenades == had - 1;
                back = step.test(t0 + 13) && tb.mover.goalIs(o.side);
                // one of its side at the slit's other place beside it, behind the wall from the burst: holds till it; in
                // the room near the burst: not
                long other = o.slit.sides()[0] == o.side ? o.slit.sides()[o.slit.sides().length - 1] : o.slit.sides()[0];
                mate.setPos(BlockPos.getX(other) + 0.5, BlockPos.getY(other), BlockPos.getZ(other) + 0.5);
                holds = other != o.side && AiBunker.holds(mb, level);
                mate.setPos(sx + 8.5, sy, sz + 3.5);
                runs = !AiBunker.holds(mb, level);
                mate.setPos(sx - 30.5, sy, sz + 1.5);
                if (g != null) g.discard();
                step.test(t0 + 14);
                ended = op.get() == null && l.next.getOrDefault(side, 0L) == t0 + 14 + AiBunkerBase.NEXT;
                step.test(t0 + 20);
                ended &= op.get() == null;
            }
            check.check("entityview: bunker throws: begun, out once worked out, a grenade thrown, back beside the slit, ended at its burst, none again too soon ("
                    + (o != null) + " " + out + " " + thrown + " " + back + " " + ended + ")", o != null && out && thrown && back && ended);
            check.check("entityview: bunker throws: one of its side behind the wall from the burst holds till it, in the room it does not (" + holds + " " + runs + ")",
                    holds && runs);
            // the tries out: one of its side where the burst would be
            long t1 = t0 + 220;
            known.accept(t1);
            mate.setPos(sx + 5.5, sy, sz + 5.5);
            tm.setPos(sx + 16.5, sy, sz + 1.5);
            step.test(t1);
            o = op.get();
            int no = AiBunkerBase.noThrow;
            had = tb.grenades;
            if (o != null) {
                stand.accept(o.side);
                for (int i = 0; i < 4; i++) step.test(t1 + 5 + 5 * i);
            }
            check.check("entityview: bunker throws: one of its side where it would burst, none thrown after its tries", o != null && o.tries == AiBunkerBase.OUT_TRIES
                    && op.get() == null && AiBunkerBase.noThrow == no + 1 && tb.grenades == had);
            // unsafe: worked out with none there, one there by the time it is out
            long t2 = t1 + 240;
            known.accept(t2);
            mate.setPos(sx - 30.5, sy, sz + 1.5);
            step.test(t2);
            o = op.get();
            no = AiBunkerBase.noThrow;
            boolean wasOut = false;
            if (o != null) {
                stand.accept(o.side);
                step.test(t2 + 5);
                if (o.ready != null) {
                    wasOut = o.phase == AiBunkerBase.OUT;
                    @SuppressWarnings("unchecked") Vec3 b = ((AiGrenadesBase.Throw<Vec3>) o.ready).burst();
                    mate.setPos(b.x, b.y, b.z);
                    stand.accept(o.slit.front());
                    step.test(t2 + 6);
                }
            }
            check.check("entityview: bunker throws: one of its side come where it would burst by the time it is out, none thrown",
                    wasOut && op.get() == null && AiBunkerBase.noThrow == no + 1 && tb.grenades == had);
            // too long out
            long t3 = t2 + 220;
            known.accept(t3);
            mate.setPos(sx - 30.5, sy, sz + 1.5);
            step.test(t3);
            o = op.get();
            no = AiBunkerBase.noThrow;
            wasOut = false;
            if (o != null) {
                stand.accept(o.side);
                step.test(t3 + 5);
                wasOut = o.phase == AiBunkerBase.OUT;
                step.test(t3 + 5 + AiBunkerBase.OUT_MAX + 1);
            }
            check.check("entityview: bunker throws: too long out, none thrown", wasOut && op.get() == null && AiBunkerBase.noThrow == no + 1 && tb.grenades == had);
            // too long on its way (the building known again by then)
            long t4 = t3 + 280;
            known.accept(t4);
            tm.setPos(sx + 16.5, sy, sz - 6.5);
            int late = AiBunkerBase.lost[1];
            boolean going = step.test(t4) && op.get() != null;
            known.accept(t4 + AiBunkerBase.GO_MAX + 1);
            step.test(t4 + AiBunkerBase.GO_MAX + 1);
            check.check("entityview: bunker throws: too long on its way, lost", going && op.get() == null && AiBunkerBase.lost[1] == late + 1);
            // the foe gone
            long t5 = t4 + 820;
            known.accept(t5);
            int gone = AiBunkerBase.lost[3];
            going = step.test(t5) && op.get() != null;
            tb.memory.contacts().clear();
            step.test(t5 + AiBunkerBase.AGAIN);
            tb.memory.contacts().add(foe);
            check.check("entityview: bunker throws: the foe gone, lost", going && op.get() == null && AiBunkerBase.lost[3] == gone + 1);
            // the thrower gone to another side: its throw ended when one still of the side it left steps
            long t6 = t5 + 220;
            known.accept(t6);
            going = step.test(t6) && op.get() != null;
            AiTeams.join(level, tm, "throws_b");
            mate.setPos(sx - 30.5, sy, sz + 1.5);
            AiBunker.step(new AiSoldier(), mb, level, t6 + 1);
            AiTeams.join(level, tm, "throws_a");
            check.check("entityview: bunker throws: the thrower gone to another side, its throw ended",
                    going && op.get() == null && l.next.getOrDefault(side, 0L) == t6 + 1 + AiBunkerBase.NEXT);
            // a slit too far (the foe as near as NEAR): none begun
            long t7 = t6 + 230;
            known.accept(t7);
            tm.setPos(sx + 6.5 + 50, sy, sz + 5.5);
            check.check("entityview: bunker throws: a slit too far, none begun", !step.test(t7) && op.get() == null);
        } finally {
            AiGrenades.on = grenades;
            tb.memory.contacts().clear();
            l.ops.clear();
            l.next.clear();
            tm.discard();
            mate.discard();
        }
    }

    /** the throws' site (bunkerThrows): up in the air, a floor, a wall two thick along x with a slit; the map wants it now */
    // N10's: three houses for the entries the stages do not make (gone with N10's cleanup)
    private int ex, ey, ez;

    /** a room w by d inside its walls, a roof on it, a way in doorWidth wide in its wall at z0+d+1 from x doorX; a floor round it */
    private void entryHouse(int x0, int z0, int w, int d, int doorX, int doorWidth) {
        for (int x = x0 - 3; x <= x0 + w + 4; x++)
            for (int z = z0 - 3; z <= z0 + d + 5; z++) {
                level.setBlock(new BlockPos(x, ey - 1, z), Blocks.STONE.defaultBlockState(), 2);
                boolean in = x >= x0 && x <= x0 + w + 1 && z >= z0 && z <= z0 + d + 1, wall = in && (x == x0 || x == x0 + w + 1 || z == z0 || z == z0 + d + 1);
                boolean door = z == z0 + d + 1 && x >= doorX && x < doorX + doorWidth;
                for (int up = 0; up < 3; up++) level.setBlock(new BlockPos(x, ey + up, z), (wall && !(door && up < 2) ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 2);
                level.setBlock(new BlockPos(x, ey + 3, z), (in ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 2);
            }
    }

    private void entryHouses() {
        ex = X + 20;
        ey = y + 80;
        ez = Z + 40;
        // a: four by four, a door one wide; b: twelve by five, one wide; c: four by four, an opening three wide; d: four
        // wide and three deep, one wide
        entryHouse(ex, ez, 4, 4, ex + 2, 1);
        entryHouse(ex + 12, ez, 12, 5, ex + 18, 1);
        entryHouse(ex + 34, ez, 4, 4, ex + 35, 3);
        entryHouse(ex + 46, ez, 4, 3, ex + 48, 1);
        TacticalMap.of(level).want(ex + 26, ey, ez + 4, 36, 6);
    }

    /** the houses' blocks in the map's snapshots as in the level: open where air, not where a block */
    private boolean entryHousesRead() {
        TacticalMap map = TacticalMap.of(level);
        for (int x = ex - 3; x <= ex + 55; x++)
            for (int z = ez - 3; z <= ez + 10; z++)
                for (int up = -1; up <= 3; up++) {
                    byte v = map.voxel(x, ey + up, z);
                    if (v == Voxel.UNKNOWN || Voxel.open(v) != level.getBlockState(new BlockPos(x, ey + up, z)).isAir()) return false;
                }
        return true;
    }

    /**
     * entries the stages do not make, by what comes of them: a way in found and its places out of the room, a room fought
     * in with one of the side in it, by it and gone, a room too wide for the burst, a room shallower than the aim, an
     * opening too wide to go in by
     */
    private void entries() {
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy"));
        Mob bm = (Mob) type.create(level, EntitySpawnReason.COMMAND), mm = (Mob) type.create(level, EntitySpawnReason.COMMAND);
        bm.setPos(ex + 2.5, ey, ez + 8.5);
        mm.setPos(ex + 2.5, ey, ez + 2.5);
        for (Mob m : new Mob[] {bm, mm}) {
            m.setNoGravity(true);
            level.addFreshEntity(m);
            AiTeams.join(level, m, "n10entry");
        }
        AiBot bot = AiBots.attach(bm, AiProfile.SOLDIER);
        AiBots.attach(mm, AiProfile.SOLDIER);
        long tick = level.getGameTime();
        int[] id = {-9100};
        java.util.function.BiFunction<double[], Boolean, TargetMemory.Contact> contact = (at, place) -> {
            TargetMemory.Contact c = new TargetMemory.Contact(id[0]--);
            c.x = c.lostX = at[0];
            c.y = c.lostY = at[1];
            c.z = c.lostZ = at[2];
            c.place = place;
            return c;
        };
        boolean found = false, placesOut = false, foughtIn = false, foughtBy = false, foughtGone = false, wide = false, shallow = false, tooWide = false;
        String how = "";
        try {
            // a: the way in one wide, its door, the aim DEEP cells in from it, the places beside it out of the room
            AiEntryBase.Op<AiBot, Vec3> a = AiEntryBase.find(AiEntry.STAFF, bot, level, contact.apply(new double[] {ex + 2.5, ey, ez + 2.5}, false), tick);
            found = a.way != null && a.way.width == 1 && a.door.equals(new Vec3(ex + 2.5, ey + 1.1, ez + 5.5)) && a.aim.equals(new Vec3(ex + 2.5, ey, ez + 1.5));
            placesOut = a.plan != null && a.places.size() >= 2;
            for (long[] pl : a.places) placesOut &= a.plan != null && a.plan.room(pl[0]) != a.room;
            how = " a: way " + (a.way == null ? "none" : a.way.width) + " door " + a.door + " aim " + a.aim + " places " + a.places.size();
            // a, fought in: one of its side in there (no grenade); just behind the wall by where the foe fell (none);
            // gone (one may go in)
            TargetMemory.Contact fought = contact.apply(new double[] {ex + 2.5, ey, ez + 1.5}, true);
            foughtIn = AiEntryBase.find(AiEntry.STAFF, bot, level, fought, tick + 1).noFrag;
            mm.setPos(ex + 2.5, ey, ez - 1.5);
            foughtBy = AiEntryBase.find(AiEntry.STAFF, bot, level, fought, tick + 1 + AiEntryBase.FRAG_AGAIN).noFrag;
            mm.setPos(ex + 2.5, ey, ez + 40.5);
            foughtGone = !AiEntryBase.find(AiEntry.STAFF, bot, level, fought, tick + 1 + 2 * AiEntryBase.FRAG_AGAIN).noFrag;
            // b: a room twelve wide fought in: its far corners out of a grenade's reach, none goes in
            AiEntryBase.Op<AiBot, Vec3> b = AiEntryBase.find(AiEntry.STAFF, bot, level, contact.apply(new double[] {ex + 13.5, ey, ez + 1.5}, true), tick + 40);
            wide = b.way != null && b.noFrag;
            // d: three deep: the aim at its back wall
            AiEntryBase.Op<AiBot, Vec3> d = AiEntryBase.find(AiEntry.STAFF, bot, level, contact.apply(new double[] {ex + 47.5, ey, ez + 1.5}, false), tick + 41);
            shallow = d.way != null && d.aim.equals(new Vec3(ex + 48.5, ey, ez + 1.5));
            // c: its only way in three wide: none
            AiEntryBase.Op<AiBot, Vec3> c = AiEntryBase.find(AiEntry.STAFF, bot, level, contact.apply(new double[] {ex + 36.5, ey, ez + 2.5}, false), tick + 42);
            tooWide = c.way == null;
            how += "; b way " + (b.way != null) + " noFrag " + b.noFrag + "; d aim " + d.aim + "; c way " + (c.way != null);
        } finally {
            int team = AiSquads.team(bot).hashCode();
            java.util.Map<Long, AiEntryBase.Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
            if (ops != null) ops.values().removeIf(o -> o.team == team);
            bm.discard();
            mm.discard();
        }
        check.check("entityview: an entry's way in, door, aim and places out of the room (" + found + " " + placesOut + ");" + how, found && placesOut);
        check.check("entityview: a room fought in: no grenade with one of its side in it or by where the foe fell, one when gone (" + foughtIn + " " + foughtBy + " "
                + foughtGone + ")", foughtIn && foughtBy && foughtGone);
        check.check("entityview: a room too wide for the burst no grenade, one shallower the aim at its back wall, an opening three wide no entry (" + wide + " "
                + shallow + " " + tooWide + ")", wide && shallow && tooWide);
    }

    private void throwSite() {
        int sx = X + 20, sy = y + 60, sz = Z;
        for (int cx = (sx - 4) >> 4; cx <= (sx + 64) >> 4; cx++)
            for (int cz = (sz - 16) >> 4; cz <= (sz + 28) >> 4; cz++) level.setChunkForced(cx, cz, true);
        for (int x = sx; x <= sx + 64; x++)
            for (int z = sz - 12; z <= sz + 24; z++) level.setBlock(new BlockPos(x, sy - 1, z), Blocks.STONE.defaultBlockState(), 2);
        for (int z = sz; z <= sz + 12; z++)
            for (int x = sx + 10; x <= sx + 11; x++)
                for (int up = 0; up <= 2; up++) level.setBlock(new BlockPos(x, sy + up, z), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(new BlockPos(sx + 10, sy + 1, sz + 5), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(new BlockPos(sx + 11, sy + 1, sz + 5), Blocks.AIR.defaultBlockState(), 2);
        TacticalMap.of(level).want(sx + 30, sy, sz + 6, 40, 6);
    }

    boolean tick() {
        t++;
        if (t == 0) {
            level.setChunkForced(X >> 4, Z >> 4, true);
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    level.setBlockAndUpdate(new BlockPos(X + dx, y, Z + dz), Blocks.STONE.defaultBlockState());
                    for (int up = 1; up < 5; up++) level.setBlockAndUpdate(new BlockPos(X + dx, y + up, Z + dz), Blocks.AIR.defaultBlockState());
                }
            var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy"));
            dummy = (Mob) type.create(level, EntitySpawnReason.COMMAND);
            dummy.setPos(X + 0.5, y + 1, Z + 0.5);
            level.addFreshEntity(dummy);
            PlayerTeam team = level.getScoreboard().getPlayerTeam(TEAM);
            if (team == null) team = level.getScoreboard().addPlayerTeam(TEAM);
            level.getScoreboard().addPlayerToTeam(dummy.getScoreboardName(), team);
            stand = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
            stand.setPos(X + 2.5, y + 1, Z + 0.5);
            // a tag on the stand and the arrow (Body.tagged), none on the dummy
            stand.addTag("gunfeel_check");
            level.addFreshEntity(stand);
            arrow = net.minecraft.world.entity.EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
            arrow.setPos(X - 1.5, y + 2, Z + 1.5);
            arrow.addTag("gunfeel_check");
            arrow.setNoGravity(true);
            arrow.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(arrow);
            river();
            throwSite();
            entryHouses();
            deep = (Mob) type.create(level, EntitySpawnReason.COMMAND);
            deep.setPos(RX + 0.5, y - 1, Z - 3 + 0.5);
            level.addFreshEntity(deep);
            ford = (Mob) type.create(level, EntitySpawnReason.COMMAND);
            ford.setPos(RX + 0.5, y, Z + 3 + 0.5);
            level.addFreshEntity(ford);
            return false;
        }
        if (t < SETTLE) return false;
        // (N10's houses read into the map first, as they stand)
        if (t < SETTLE + 400 && !entryHousesRead()) return false;
        EntityView view = new LevelEntities(level);
        for (Entity e : List.of(dummy, stand, arrow)) same("standing " + name(e), e);
        commanderPorts();
        oneBody(view);
        owners();
        inWater();
        near(view);
        players(view);
        livingOnly();
        dummy.setPos(dummy.getX() + 0.3, dummy.getY(), dummy.getZ() - 0.2);
        dummy.setYRot(37);
        dummy.setYHeadRot(55);
        dummy.setXRot(12);
        dummy.setPose(Pose.CROUCHING);
        dummy.setDeltaMovement(0.1, 0.2, 0.3);
        dummy.setSprinting(true);
        same("moved, turned, crouched and pushed the same tick: dummy", dummy);
        check.check("entityview: the dummy crouching is crouching to its Body", EntityBody.of(dummy).crouching());
        // BodyControl.stance: the game's pose it sets is the stance its Body reads back (lying: the swimming pose)
        BodyControl control = CoreServices.load(BodyControl.class, BodyControl.MISSING);
        Body db = EntityBody.of(dummy);
        boolean set = true;
        for (byte s : new byte[] {Stance.PRONE, Stance.STAND, Stance.CROUCH, Stance.PRONE}) {
            control.stance(db, s);
            set &= db.stance() == s && dummy.getPose() == (s == Stance.STAND ? Pose.STANDING : s == Stance.CROUCH ? Pose.CROUCHING : Pose.SWIMMING);
        }
        same("lying by BodyControl: dummy", dummy);
        check.check("entityview: the dummy lying is crawling to its Body, as the game's isVisuallyCrawling", db.crawling() && dummy.isVisuallyCrawling());
        // a player (the server's fake one): flying as in creative and gliding are its Body's flying and fallFlying
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setPos(X + 0.5, y + 1, Z - 1.5);
        player.getAbilities().flying = true;
        player.startFallFlying();
        same("flying and gliding: player", player);
        Body pb = EntityBody.of(player);
        boolean flew = pb.flying() && pb.fallFlying() && player.isFallFlying();
        player.getAbilities().flying = false;
        player.stopFallFlying();
        same("landed: player", player);
        // the looks the war seldom takes (N02's check): a player crouching but moving close at a mob's back, so not
        // creeping, and one with its middle at the mob's very eye
        var voxels = AiBots.voxels(level);
        player.setPose(Pose.CROUCHING);
        player.setPos(dummy.getX() - dummy.getLookAngle().x * 1.2, dummy.getY(), dummy.getZ() - dummy.getLookAngle().z * 1.2);
        AiCheckSpread.known(player, new net.minecraft.world.phys.Vec3(0.05, 0, 0));
        int behind = Senses.look(voxels, null, dummy, player, AiProfile.SOLDIER);
        boolean crept = SensesBase.creeping(EntityBody.of(player));
        player.setPose(Pose.STANDING);
        AiCheckSpread.known(player, net.minecraft.world.phys.Vec3.ZERO);
        player.setPos(dummy.getX(), dummy.getEyeY() - player.getBbHeight() * 0.6, dummy.getZ());
        int there = Senses.look(voxels, null, dummy, player, AiProfile.SOLDIER);
        player.setPos(X + 0.5, y + 1, Z - 1.5);
        // a hold's first ticks and a mob moving out of a hold (N03's check: the stands' bots seldom ask them), and a
        // call-out with the server's aiVoices off, through the check when it runs
        Mob holder = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy")).create(level, EntitySpawnReason.COMMAND);
        holder.setPos(X - 2.5, y + 1, Z + 2.5);
        level.addFreshEntity(holder);
        AiBot held = AiBots.attach(holder, AiProfile.SOLDIER);
        {
            long now = level.getGameTime(), at = held.holdAt, since = held.holdSince, saidAt = held.saidAt;
            holder.setDeltaMovement(0.3, 0, 0);
            AiHold.held(held, now);
            boolean settling = !AiHold.moving(held);
            held.holdAt = Long.MIN_VALUE;
            boolean moves = AiHold.moving(held);
            held.holdAt = at;
            held.holdSince = since;
            boolean off = !AiVoiceBase.say(level, held, AiVoiceBase.Line.CONTACT, now, false);
            check.check("entityview: a hold's first ticks are no move, out of a hold a mob at 0.3 moves; with aiVoices off nothing is said",
                    settling && moves && off && held.saidAt == saidAt);
        }
        // N04's check: cases of the bots' registry and claims the war seldom takes: one on a level with no AI mob,
        // another entity under a bot's id (one gone and its id taken), a cell its old holder left after another took it,
        // a claim of one no longer among the bots
        Mob other = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy")).create(level, EntitySpawnReason.COMMAND);
        other.setPos(X - 3.5, y + 1, Z + 3.5);
        level.addFreshEntity(other);
        AiBot second = AiBots.attach(other, AiProfile.SOLDIER);
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        Entity far = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(nether, EntitySpawnReason.COMMAND);
        boolean noLevel = AiBots.get(far) == null;
        Entity namesake = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        namesake.setId(holder.getId());
        boolean reused = AiBots.get(namesake) == null && AiBots.get(holder) == held;
        long cell = BlockPos.asLong(X - 3, y + 1, Z + 3), next = BlockPos.asLong(X - 3, y + 1, Z + 4);
        AiBots.claim(held, cell, Long.MIN_VALUE);
        AiBots.claim(second, cell, Long.MIN_VALUE);
        AiBots.claim(held, next, Long.MIN_VALUE);
        boolean taken = AiBots.heldByOthers(held).test(cell) && !AiBots.heldByOthers(second).test(cell);
        // the second out of the registry, its claim left: no friend's spot of it
        AiBotsBase.PerLevelBase<?> registry = AiBotsBase.LEVELS.get(level);
        registry.bots.remove(other.getId());
        long[][] spots = AiBots.friendsSpots(held);
        boolean gone = java.util.Arrays.stream(spots[0]).noneMatch(c -> c == cell);
        AiBots.claim(second, Long.MIN_VALUE);
        AiBots.claim(held, Long.MIN_VALUE);
        check.check("entityview: no AI mob on a level without one, nor under a bot's id; a cell taken stays its taker's; a mob gone from the bots has no friend's spot",
                noLevel && reused && taken && gone);
        // N05a's check: the line of fire's cases the war seldom takes: a level with no AI mob, a line too short, a
        // shooter no AI mob (no lead), a player of the shooter's team in the line (its known movement), the same one
        // watching only
        Vec3 eye = holder.getEyePosition();
        boolean lineNoLevel = !AiBots.friendInLine(nether, holder, eye, eye.add(0, 0, -6), AiGunner.CLEAR_CONE);
        boolean lineShort = !AiBots.friendInLine(level, holder, eye, eye, AiGunner.CLEAR_CONE);
        Mob plain = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        plain.setPos(X + 6.5, y + 1, Z + 6.5);
        Vec3 plainEye = plain.getEyePosition();
        boolean lineNoLead = !AiBots.friendInLine(level, plain, plainEye, plainEye.add(0, 6, 0), AiGunner.CLEAR_CONE);
        AiTeams.join(level, holder, "n05line");
        var mate = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("n05line".getBytes()), "n05line"));
        mate.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        mate.snapTo(X - 2.5, y + 1, Z - 1.5, 0F, 0F);
        level.addNewPlayer(mate);
        level.getScoreboard().addPlayerToTeam(mate.getScoreboardName(), level.getScoreboard().getPlayerTeam("n05line"));
        boolean mateHit = AiBots.friendInLine(level, holder, eye, eye.add(0, 0, -6), AiGunner.CLEAR_CONE);
        mate.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        boolean mateWatching = !AiBots.friendInLine(level, holder, eye, eye.add(0, 0, -6), AiGunner.CLEAR_CONE);
        level.removePlayerImmediately(mate, Entity.RemovalReason.DISCARDED);
        level.getScoreboard().removePlayerFromTeam(mate.getScoreboardName());
        level.getScoreboard().removePlayerFromTeam(holder.getScoreboardName());
        level.getScoreboard().removePlayerTeam(level.getScoreboard().getPlayerTeam("n05line"));
        check.check("entityview: the line of fire on a level with no AI mob, too short, of a shooter no AI mob: clear; a player of its team in it: held, watching only: clear ("
                + lineNoLevel + " " + lineShort + " " + lineNoLead + " " + mateHit + " " + mateWatching + ")",
                lineNoLevel && lineShort && lineNoLead && mateHit && mateWatching);
        // N05b's check: the gunner's cases the war seldom takes: the lead's muzzle off, no gun in hand (the dummy's),
        // one of its own in the body's line alone (the body facing +z, the head -x, the aim +x), the aim at its gun,
        // no aim from a crouch
        AiGunner hg = held.gunner;
        hg.tickLevel = level;
        holder.setYRot(0F);
        holder.setYBodyRot(0F);
        holder.setYHeadRot(90F);
        holder.setXRot(0F);
        Mob ahead = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy")).create(level, EntitySpawnReason.COMMAND);
        ahead.setPos(X - 2.5, y + 1, Z + 6.5);
        level.addFreshEntity(ahead);
        AiBots.attach(ahead, AiProfile.SOLDIER);
        hg.aim(holder.getEyePosition().add(8, 0, 0));
        AiBotsBase.leadLine = false;
        boolean bodyLineNoLead = hg.friendInLine();
        AiBotsBase.leadLine = true;
        boolean bodyLine = hg.friendInLine();
        hg.aim(AiLean.eye(holder).add(0, -AiGunnerBase.MUZZLE_DROP, 0));
        boolean noOwnLine = !hg.ownCover();
        hg.aim(null);
        boolean noAimCrouched = !hg.clearCrouched(level);
        check.check("entityview: the gunner keeps the body's line clear of its own, with the lead and without; the aim at its gun is no cover; no aim, no clear crouch ("
                + bodyLineNoLead + " " + bodyLine + " " + noOwnLine + " " + noAimCrouched + ")", bodyLineNoLead && bodyLine && noOwnLine && noAimCrouched);
        ahead.discard();
        other.discard();
        holder.discard();
        // a block's kind for each of its ways
        byte[] kinds = {AiBlockKinds.of(Blocks.AIR.defaultBlockState()), AiBlockKinds.of(Blocks.WATER.defaultBlockState()),
                AiBlockKinds.of(Blocks.LADDER.defaultBlockState()), AiBlockKinds.of(Blocks.SPAWNER.defaultBlockState()),
                AiBlockKinds.of(Blocks.CHEST.defaultBlockState()), AiBlockKinds.of(Blocks.STONE.defaultBlockState()),
                AiBlockKinds.of(Blocks.OAK_DOOR.defaultBlockState()), AiBlockKinds.of(Blocks.BRICKS.defaultBlockState()),
                AiBlockKinds.of(Blocks.BRICKS.defaultBlockState())};
        byte[] wantKinds = {AiBlockKinds.NEUTRAL, AiBlockKinds.NEUTRAL, AiBlockKinds.MARKER, AiBlockKinds.NEUTRAL, AiBlockKinds.MARKER, AiBlockKinds.NATURAL,
                AiBlockKinds.NEUTRAL, AiBlockKinds.BUILT, AiBlockKinds.BUILT};
        check.check("entityview: the kinds of air, water, a ladder, a spawner, a chest, stone, a door, bricks (twice) " + java.util.Arrays.toString(kinds),
                java.util.Arrays.equals(kinds, wantKinds));
        // N06a: the block table core reads (air, a liquid, a block entity, by the state's number) says what the game's
        // state says, on every state of the registry this server has (its mods' liquids, waterlogged states too)
        acup.gunfeel.host.BlockTable table = CoreServices.load(acup.gunfeel.host.BlockTable.class, null);
        int states = 0, airDiff = 0, fluidDiff = 0, entityDiff = 0, fluids = 0, waterlogged = 0, modFluids = 0, entities = 0;
        for (net.minecraft.world.level.block.state.BlockState st : net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY) {
            int n = acup.gunfeel.BlockStates.number(st);
            states++;
            boolean fluid = !st.getFluidState().isEmpty();
            if (fluid) fluids++;
            var wl = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
            if (st.hasProperty(wl) && st.getValue(wl)) waterlogged++;
            if (fluid && !BuiltInRegistries.FLUID.getKey(st.getFluidState().getType()).getNamespace().equals("minecraft")) modFluids++;
            if (st.hasBlockEntity()) entities++;
            if (table.air(n) != st.isAir()) airDiff++;
            if ((table.fluidKind(n) != acup.gunfeel.host.BlockTable.NO_FLUID) != fluid) fluidDiff++;
            if (table.blockEntity(n) != st.hasBlockEntity()) entityDiff++;
        }
        check.out("     entityview: the block table against the game's states: " + states + " states (" + fluids + " with a liquid, " + modFluids
                + " a mod's, " + waterlogged + " waterlogged, " + entities + " with a block entity); differ: air " + airDiff + ", liquid " + fluidDiff
                + ", block entity " + entityDiff);
        check.check("entityview: the block table's air, liquid and block entity are the game's on every state of the registry",
                states > 0 && modFluids > 0 && waterlogged > 0 && airDiff == 0 && fluidDiff == 0 && entityDiff == 0);
        // the block table's climbable and doors (core's AiDoorsBase reads them) against the game's state and AiDoors.byHand
        int climbs = 0, doors = 0, gates = 0, hatches = 0, byHands = 0, opens = 0, climbDiff = 0, doorDiff = 0;
        for (net.minecraft.world.level.block.state.BlockState st : net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY) {
            int n = acup.gunfeel.BlockStates.number(st);
            boolean climb = st.is(net.minecraft.tags.BlockTags.CLIMBABLE);
            if (climb) climbs++;
            if (table.climbable(n) != climb) climbDiff++;
            var b = st.getBlock();
            boolean door = b instanceof net.minecraft.world.level.block.DoorBlock, gate = b instanceof net.minecraft.world.level.block.FenceGateBlock,
                    hatch = b instanceof net.minecraft.world.level.block.TrapDoorBlock, hand = AiDoors.byHand(st);
            boolean open = door ? st.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) : gate ? st.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN)
                    : hatch && st.getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN);
            if (door) doors++;
            if (gate) gates++;
            if (hatch) hatches++;
            if (hand) byHands++;
            if (open) opens++;
            int want = (door ? acup.gunfeel.host.BlockTable.DOOR : 0) | (gate ? acup.gunfeel.host.BlockTable.GATE : 0) | (hatch ? acup.gunfeel.host.BlockTable.HATCH : 0)
                    | (hand ? acup.gunfeel.host.BlockTable.BY_HAND : 0) | (open ? acup.gunfeel.host.BlockTable.OPEN : 0);
            if (table.doorState(n) != want) doorDiff++;
        }
        check.out("     entityview: climbable and doors against the game's states: " + climbs + " climbable, " + doors + " doors, " + gates + " gates, " + hatches
                + " hatches, " + byHands + " by hand, " + opens + " open; differ: climbable " + climbDiff + ", door " + doorDiff);
        check.check("entityview: the block table's climbable and door bits are the game's (and AiDoors.byHand) on every state of the registry",
                climbs > 0 && doors > 0 && gates > 0 && hatches > 0 && byHands > 0 && byHands < doors + gates + hatches && climbDiff == 0 && doorDiff == 0);
        // N07a: what hearing reads of the entities, the game's against the view core reads: the players (in order,
        // watching ones too) and their creative and spectating, the projectiles and the living by a sound (in order,
        // spectators out) and the projectiles' owners, the stands' tag
        {
            double px = X + 20.5, py = y + 1, pz = Z + 20.5;
            var ears = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
            String[] modes = {"n07survival", "n07creative", "n07spectator"};
            net.minecraft.world.level.GameType[] games = {net.minecraft.world.level.GameType.SURVIVAL, net.minecraft.world.level.GameType.CREATIVE,
                    net.minecraft.world.level.GameType.SPECTATOR};
            for (int i = 0; i < 3; i++) {
                var fp = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                        new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(modes[i].getBytes()), modes[i]));
                fp.setGameMode(games[i]);
                // the spectator out of the others' sounds' reach (UNSEEN_SOUND): by a player in the fight it hushes nothing
                fp.snapTo(px + (i == 2 ? 3 : i * 0.3), py, pz, 0F, 0F);
                level.addNewPlayer(fp);
                ears.add(fp);
            }
            var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            cow.setPos(px - 0.5, py, pz + 0.5);
            level.addFreshEntity(cow);
            var tagged = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            tagged.setPos(px + 0.5, py, pz - 0.5);
            tagged.addTag(AiBots.TARGET_TAG);
            level.addFreshEntity(tagged);
            var owned = new net.minecraft.world.entity.projectile.arrow.Arrow(level, px + 1, py + 1, pz, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            owned.setOwner(dummy);
            level.addFreshEntity(owned);
            var stray = new net.minecraft.world.entity.projectile.arrow.Arrow(level, px - 1, py + 1, pz, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            level.addFreshEntity(stray);
            Body[] got = new Body[64];
            int np = view.players(got);
            var gamePlayers = level.players();
            int gameNp = gamePlayers.size();
            boolean playersSame = np == gameNp;
            for (int i = 0; playersSame && i < np; i++) {
                var gp = gamePlayers.get(i);
                playersSame = got[i] == EntityBody.of(gp) && got[i].creative() == gp.isCreative() && got[i].spectator() == gp.isSpectator()
                        && got[i].alive() == gp.isAlive();
            }
            double r = 3;
            var gameShots = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, new AABB(px - r, py - r, pz - r, px + r, py + r, pz + r));
            int ns = view.near(EntityView.PROJECTILE, px - r, py - r, pz - r, px + r, py + r, pz + r, got);
            boolean shotsSame = ns == gameShots.size() && ns == 2;
            for (int i = 0; shotsSame && i < ns; i++) {
                var o = gameShots.get(i).getOwner();
                shotsSame = got[i] == EntityBody.of(gameShots.get(i)) && got[i].owner() == (o == null ? null : EntityBody.of(o))
                        && got[i].x() == gameShots.get(i).getX() && got[i].y() == gameShots.get(i).getY() && got[i].z() == gameShots.get(i).getZ();
            }
            var gameLiving = level.getEntitiesOfClass(LivingEntity.class, new AABB(px - r, py - r, pz - r, px + r, py + r, pz + r));
            int nl = view.near(EntityView.LIVING, px - r, py - r, pz - r, px + r, py + r, pz + r, got);
            boolean livingSame = nl == gameLiving.size() && nl >= 4;
            boolean spectatorOut = true;
            for (int i = 0; livingSame && i < nl; i++) {
                livingSame = got[i] == EntityBody.of(gameLiving.get(i)) && got[i].tagged(AiBots.TARGET_TAG) == gameLiving.get(i).entityTags().contains(AiBots.TARGET_TAG);
                if (gameLiving.get(i) == ears.get(2)) spectatorOut = false;
            }
            java.util.Arrays.fill(got, null);
            // the sounds the war seldom makes, each its way (who made it, as the stands' watcher is told): by a
            // watching player, a creative player's shot: no one's to hear; a player's shot: the player's (an AI mob 8
            // blocks off hears it); on a level with no AI mob: none; then with no player by: a cow's call: no news; a
            // shot with no owner and one of a mob not of the AI: no one's, heard; music: none
            var ear = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            ear.setPos(px + 8, py, pz);
            level.addFreshEntity(ear);
            AiBots.attach(ear, AiProfile.SOLDIER);
            Holder<net.minecraft.sounds.SoundEvent> n07 = Holder.direct(net.minecraft.sounds.SoundEvent.createFixedRangeEvent(Identifier.parse("ntm_gunfeel:n07"), 16F));
            var traceWas = AiBots.soundTrace;
            var told = new java.util.ArrayList<String>();
            AiBots.soundTrace = (lv, s) -> {
                if (s.name().equals("ntm_gunfeel:n07")) told.add(s.ofMob() + " " + s.ofPlayer());
            };
            var sp = ears.get(2);
            AiBots.sound(level, sp.getX(), sp.getY() + 1, sp.getZ(), n07, net.minecraft.sounds.SoundSource.PLAYERS, 1F);
            var byCreative = new net.minecraft.world.entity.projectile.arrow.Arrow(level, px, py, pz + 5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            byCreative.setOwner(ears.get(1));
            level.addFreshEntity(byCreative);
            AiBots.sound(level, px, py, pz + 5, n07, net.minecraft.sounds.SoundSource.BLOCKS, 1F);
            boolean quiet = told.isEmpty() && AiBots.get(ear).memory.noise() == null;
            byCreative.setOwner(ears.get(0));
            AiBots.sound(level, px, py, pz + 5, n07, net.minecraft.sounds.SoundSource.BLOCKS, 1F);
            boolean earHeard = AiBots.get(ear).memory.noise() != null;
            byCreative.discard();
            // a level with no AI mob
            ServerLevel noAi = level.getServer().getLevel(Level.NETHER);
            if (noAi != null) AiBots.sound(noAi, 0, 64, 0, n07, net.minecraft.sounds.SoundSource.BLOCKS, 1F);
            for (var fp : ears) level.removePlayerImmediately(fp, Entity.RemovalReason.DISCARDED);
            AiBots.sound(level, cow.getX(), cow.getY(), cow.getZ(), n07, net.minecraft.sounds.SoundSource.NEUTRAL, 1F);
            AiBots.sound(level, stray.getX(), stray.getY(), stray.getZ(), n07, net.minecraft.sounds.SoundSource.BLOCKS, 1F);
            AiBots.sound(level, owned.getX(), owned.getY(), owned.getZ(), n07, net.minecraft.sounds.SoundSource.BLOCKS, 1F);
            AiBots.sound(level, px, py, pz, n07, net.minecraft.sounds.SoundSource.MUSIC, 1F);
            AiBots.soundTrace = traceWas;
            boolean soundsTaken = quiet && earHeard && told.equals(List.of("false true", "false false", "false false"));
            ear.discard();
            owned.discard();
            stray.discard();
            cow.discard();
            tagged.discard();
            check.out("     entityview: the rare sounds, who made them as the watcher was told: " + told + (quiet ? "" : ", a watching or creative player's heard")
                    + (earHeard ? "" : ", the player's shot unheard"));
            check.check("entityview: the sounds by a watching player, of a creative player's shot, a player's, a cow's, no one's, a mob's, music, on a level with no AI mob: each its way", soundsTaken);
            check.out("     entityview: hearing's reads, game against view: players " + np + "/" + gameNp + ", projectiles " + ns + "/" + gameShots.size()
                    + ", living " + nl + "/" + gameLiving.size());
            check.check("entityview: the players (creative, spectating, alive), the projectiles (their owners, where) and the living by a sound (tagged; no spectator) are the game's, in its order",
                    playersSame && np >= 3 && shotsSame && livingSame && spectatorOut);
        }
        // N07b: the hits and falls the war seldom makes, each its way: a blast no one set off (heard where it went off, no
        // one's shot); a hit of nothing, one's own, on a cow, by a mob not of the AI, a cow down, one down on a level with no
        // AI mob (none of them changes the AI mob near); one shot down by a player whose kill it is though a friend hit it
        // last (its mate knows of the player)
        {
            double bx = X + 30.5, by = y + 1, bz = Z + 30.5;
            var red = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            red.setPos(bx, by, bz);
            level.addFreshEntity(red);
            AiBots.attach(red, AiProfile.SOLDIER);
            var n7Mate = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            n7Mate.setPos(bx + 3, by, bz);
            level.addFreshEntity(n7Mate);
            AiBots.attach(n7Mate, AiProfile.SOLDIER);
            AiTeams.join(level, red, "n07bred");
            AiTeams.join(level, n7Mate, "n07bred");
            var n7Plain = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            n7Plain.setPos(bx - 3, by, bz);
            level.addFreshEntity(n7Plain);
            var target = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            target.setPos(bx - 3, by, bz + 3);
            target.addTag(AiBots.TARGET_TAG);
            level.addFreshEntity(target);
            var calf = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            calf.setPos(bx, by, bz - 3);
            level.addFreshEntity(calf);
            var foe = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("n07bfoe".getBytes()), "n07bfoe"));
            foe.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            foe.snapTo(bx + 10, by, bz + 10, 0F, 0F);
            level.addNewPlayer(foe);
            var ds = level.damageSources();
            long now = level.getGameTime();
            float sure0 = AiBots.get(red).confidence.value(now);
            AiBots.hurt(red, ds.badRespawnPointExplosion(new net.minecraft.world.phys.Vec3(bx + 4, by, bz + 4)), 2F);
            var blastNoise = AiBots.get(red).memory.noise();
            boolean blastHeard = blastNoise != null && blastNoise.tick == now && blastNoise.hurt && AiBots.get(red).memory.shotTick() == Long.MIN_VALUE
                    && AiBots.get(red).confidence.value(now) < sure0;
            float sure1 = AiBots.get(red).confidence.value(now);
            AiBots.landed(target, ds.mobAttack(red), 0F);
            AiBots.landed(red, ds.mobAttack(red), 1F);
            AiBots.landed(calf, ds.mobAttack(red), 1F);
            AiBots.landed(target, ds.mobAttack(n7Plain), 1F);
            AiBots.died(calf);
            ServerLevel noAi = level.getServer().getLevel(Level.NETHER);
            if (noAi != null) {
                var n7Far = EntityTypes.ZOMBIE.create(noAi, EntitySpawnReason.COMMAND);
                n7Far.setPos(0, 64, 0);
                AiBots.died(n7Far);
            }
            boolean nothingChanged = AiBots.get(red).confidence.value(now) == sure1;
            // the foe player hit it, then a friend: the last to hit is no foe, the kill is the player's
            red.setLastHurtByPlayer(foe, 100);
            red.setLastHurtByMob(n7Mate);
            int mates0 = AiBotsBase.matesDownHeard;
            AiBots.died(red);
            boolean mateTold = AiBotsBase.matesDownHeard == mates0 + 1 && AiBots.get(n7Mate).memory.contact(foe.getId()) != null;
            boolean n7Taken = blastHeard && nothingChanged;
            // the game's distance in floats, core's against Entity.distanceTo, bit for bit; sight from a living body only
            var rnd = new java.util.Random(7);
            int distDiff = 0;
            for (int i = 0; i < 2000; i++) {
                double s1 = i < 1000 ? 30 : 30000;
                red.setPos(rnd.nextDouble() * s1 - s1 / 2, rnd.nextDouble() * 300 - 64, rnd.nextDouble() * s1 - s1 / 2);
                n7Plain.setPos(rnd.nextDouble() * s1 - s1 / 2, rnd.nextDouble() * 300 - 64, rnd.nextDouble() * s1 - s1 / 2);
                if (Float.floatToRawIntBits(AiBotsBase.distanceTo(EntityBody.of(red), EntityBody.of(n7Plain))) != Float.floatToRawIntBits(red.distanceTo(n7Plain)))
                    distDiff++;
            }
            var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, bx, by + 1, bz, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            String refused = "";
            try {
                acup.gunfeel.CoreServices.load(acup.gunfeel.host.BodyControl.class, acup.gunfeel.host.BodyControl.MISSING).sees(EntityBody.of(arrow), EntityBody.of(red));
            } catch (IllegalArgumentException e) {
                refused = e.getMessage();
            }
            check.check("entityview: core's distance in floats is the game's Entity.distanceTo, bit for bit (2000 pairs, " + distDiff
                    + " differ); sight from an arrow refused by name (" + refused + ")", distDiff == 0 && refused.equals("BodyControl.sees: from a living body only, not arrow"));
            level.removePlayerImmediately(foe, Entity.RemovalReason.DISCARDED);
            for (var e : new Entity[] {red, n7Mate, n7Plain, target, calf}) e.discard();
            level.getScoreboard().removePlayerTeam(level.getScoreboard().getPlayerTeam("n07bred"));
            check.check("entityview: a blast no one set off, hits of nothing, its own, a cow's, a plain mob's, a cow down, one on a level with no AI mob, one shot down by a player a friend hit last: each its way",
                    n7Taken && mateTold);
        }
        // the tagged (EntityView.tagged): the living with the tag in the game's order of all its entities, a player and one
        // dead among them, an arrow with the tag not; against the game's own walk
        {
            String tag = "gunfeel_tagged_check";
            double tx = X + 34.5, ty = y + 1, tz = Z + 34.5;
            var mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            mob.setPos(tx, ty, tz);
            mob.addTag(tag);
            level.addFreshEntity(mob);
            var dead = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            dead.setPos(tx + 2, ty, tz);
            dead.addTag(tag);
            level.addFreshEntity(dead);
            dead.setHealth(0F);
            var untagged = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            untagged.setPos(tx - 2, ty, tz);
            level.addFreshEntity(untagged);
            var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, tx, ty + 3, tz, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
            arrow.addTag(tag);
            level.addFreshEntity(arrow);
            var tPlayer = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("taggedcheck".getBytes()), "taggedcheck"));
            tPlayer.snapTo(tx, ty, tz + 2, 0F, 0F);
            tPlayer.addTag(tag);
            level.addNewPlayer(tPlayer);
            List<Integer> want = new ArrayList<>();
            for (Entity e : level.getAllEntities()) if (e instanceof LivingEntity && e.entityTags().contains(tag)) want.add(e.getId());
            EntityView tView = new LevelEntities(level);
            Body[] out = new Body[want.size() + 1];
            int n = tView.tagged(tag, out);
            List<Integer> got = new ArrayList<>();
            boolean same = n == want.size();
            for (int i = 0; i < Math.max(0, n); i++) {
                got.add(out[i].id());
                same &= out[i] == EntityBody.of(level.getEntity(out[i].id()));
            }
            int shortN = tView.tagged(tag, new Body[want.size() - 1]);
            check.check("entityview: the tagged living in the game's order, a player and one dead among them, an arrow not (" + got + " against " + want
                    + "; too short a room: " + shortN + ")", same && got.equals(want) && want.size() == 3 && want.contains(dead.getId())
                    && want.contains(tPlayer.getId()) && !want.contains(arrow.getId()) && shortN == -3);
            level.removePlayerImmediately(tPlayer, Entity.RemovalReason.DISCARDED);
            for (Entity e : new Entity[] {mob, dead, untagged, arrow}) e.discard();
        }
        // the AI's targets (AiBotsBase.targets): one dead since they were looked up and one whose tag was taken off are
        // kept till the next look, as before; the dead one is no look (its alive read now); at the next look both are gone
        {
            double sx = X + 38.5, sy = y + 1, sz = Z + 38.5;
            var seer = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            seer.setPos(sx, sy, sz);
            level.addFreshEntity(seer);
            AiBots.attach(seer, AiProfile.SOLDIER);
            var fell = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            fell.setPos(sx, sy, sz + 4);
            fell.addTag(AiBots.TARGET_TAG);
            level.addFreshEntity(fell);
            var untag = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            untag.setPos(sx + 2, sy, sz + 4);
            untag.addTag(AiBots.TARGET_TAG);
            level.addFreshEntity(untag);
            // and the rare ones the former code's branches take: players watching, in creative, one dead and tagged, one in
            // survival (a target); an AI mob
            // in a team tagged (a target already), one in a team dead
            net.minecraft.server.level.ServerPlayer[] ps = new net.minecraft.server.level.ServerPlayer[4];
            net.minecraft.world.level.GameType[] modes = {net.minecraft.world.level.GameType.SPECTATOR, net.minecraft.world.level.GameType.CREATIVE,
                    net.minecraft.world.level.GameType.SURVIVAL, net.minecraft.world.level.GameType.SURVIVAL};
            for (int i = 0; i < 4; i++) {
                ps[i] = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                        new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("n07c" + i).getBytes()), "n07c" + i));
                ps[i].setGameMode(modes[i]);
                ps[i].snapTo(sx - 4 - i, sy, sz, 0F, 0F);
                level.addNewPlayer(ps[i]);
            }
            ps[2].addTag(AiBots.TARGET_TAG);
            ps[2].setHealth(0F);
            var inTeam = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            inTeam.setPos(sx + 6, sy, sz);
            inTeam.addTag(AiBots.TARGET_TAG);
            level.addFreshEntity(inTeam);
            AiBots.attach(inTeam, AiProfile.SOLDIER);
            AiTeams.join(level, inTeam, "n07cblue");
            var deadInTeam = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            deadInTeam.setPos(sx + 8, sy, sz);
            level.addFreshEntity(deadInTeam);
            AiBots.attach(deadInTeam, AiProfile.SOLDIER);
            AiTeams.join(level, deadInTeam, "n07cblue");
            deadInTeam.setHealth(0F);
            AiBots.refreshTargets(level);
            List<LivingEntity> first = AiBots.targets(level);
            boolean rare = !first.contains(ps[0]) && !first.contains(ps[1]) && !first.contains(ps[2]) && first.contains(ps[3]) && first.indexOf(inTeam) == first.lastIndexOf(inTeam)
                    && first.contains(inTeam) && !first.contains(deadInTeam);
            for (var pl : ps) level.removePlayerImmediately(pl, Entity.RemovalReason.DISCARDED);
            boolean before = rare && first.contains(fell) && first.contains(untag);
            fell.setHealth(0F);
            untag.removeTag(AiBots.TARGET_TAG);
            List<LivingEntity> kept = AiBots.targets(level);
            boolean keptBoth = kept.contains(fell) && kept.contains(untag) && !fell.isAlive();
            AiBot sb = AiBots.get(seer);
            sb.perceive(AiBots.voxels(level), null, kept, level.getGameTime());
            boolean noLook = sb.memory.contact(fell.getId()) == null;
            AiBots.refreshTargets(level);
            List<LivingEntity> after = AiBots.targets(level);
            boolean bothGone = !after.contains(fell) && !after.contains(untag);
            check.check("entityview: the AI's targets keep one dead since they were looked up and one untagged till the next look, the dead one no look; then both gone ("
                    + before + " " + keptBoth + " " + noLook + " " + bothGone + ")", before && keptBoth && noLook && bothGone);
            for (Entity e : new Entity[] {seer, fell, untag, inTeam, deadInTeam}) e.discard();
            level.getScoreboard().removePlayerTeam(level.getScoreboard().getPlayerTeam("n07cblue"));
            AiBots.refreshTargets(level);
        }
        bunkerThrows();
        entityKinds();
        entries();
        // the doors the way seldom takes: a gate (and again, open now), an iron door, a hatch open and shut, a wooden door,
        // all with doors off
        BlockPos gateAt = new BlockPos(X + 12, y + 1, Z + 12), ironAt = gateAt.east(2), hatchAt = gateAt.east(4), doorAt = gateAt.east(6), offAt = gateAt.east(8);
        level.setBlock(gateAt, Blocks.OAK_FENCE_GATE.defaultBlockState(), 2);
        level.setBlock(ironAt, Blocks.IRON_DOOR.defaultBlockState(), 2);
        level.setBlock(ironAt.above(), Blocks.IRON_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
        level.setBlock(hatchAt, Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true), 2);
        level.setBlock(doorAt, Blocks.OAK_DOOR.defaultBlockState(), 2);
        level.setBlock(doorAt.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
        level.setBlock(offAt, Blocks.OAK_FENCE_GATE.defaultBlockState(), 2);
        boolean gate = AiDoors.open(level, dummy, gateAt), gateAgain = AiDoors.open(level, dummy, gateAt), iron = AiDoors.open(level, dummy, ironAt),
                hatchOpen = AiDoors.open(level, dummy, hatchAt);
        level.setBlock(hatchAt, Blocks.OAK_TRAPDOOR.defaultBlockState(), 2);
        boolean hatchShut = AiDoors.open(level, dummy, hatchAt), door = AiDoors.open(level, dummy, doorAt);
        boolean gateOpened = level.getBlockState(gateAt).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN),
                hatchOpened = level.getBlockState(hatchAt).getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN),
                doorOpened = level.getBlockState(doorAt).getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
        AiDoorsBase.on = false;
        AiDoorsBase.tick();
        boolean off = AiDoors.open(level, dummy, offAt);
        AiDoorsBase.on = true;
        AiDoorsBase.tick();
        for (BlockPos at : new BlockPos[] {gateAt, ironAt, ironAt.above(), hatchAt, doorAt, doorAt.above(), offAt})
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        check.check("entityview: a gate opens (not twice), an iron door and an open hatch not, a shut hatch and a wooden door do; with doors off nothing ("
                + gate + " " + gateAgain + " " + iron + " " + hatchOpen + " " + hatchShut + " " + door + " " + off + "; open " + gateOpened + " " + hatchOpened + " "
                + doorOpened + ")", gate && !gateAgain && !iron && !hatchOpen && hatchShut && door && !off && gateOpened && hatchOpened && doorOpened);
        check.out("     entityview: a player crouching and moving at the dummy's back noticed in " + behind + " ticks, at its eye in " + there);
        check.check("entityview: a player crouching but moving is no creeper; one at the mob's eye is noticed in its reaction time",
                !crept && there == AiProfile.SOLDIER.reaction());
        check.check("entityview: a player flying and gliding is flying and fallFlying to its Body, and not once landed",
                flew && !pb.flying() && !pb.fallFlying());
        check.check("entityview: BodyControl.stance sets the game's pose, the Body's stance() reads it back", set);
        control.stance(db, Stance.CROUCH);
        // BodyControl's walk: the game's navigation takes the cells as one path (a node a cell, its end the last), a stop
        // ends it; want sets the MoveControl's point; the dummy's MoveControl is the game's, never stuck
        int cx = dummy.getBlockX(), cy = dummy.getBlockY(), cz = dummy.getBlockZ();
        long[] cells = {BlockPos.asLong(cx, cy, cz), BlockPos.asLong(cx + 1, cy, cz), BlockPos.asLong(cx + 2, cy, cz)};
        boolean walked = control.walk(db, cells, true, 1.0) && !control.done(db) && !dummy.getNavigation().isDone();
        net.minecraft.world.level.pathfinder.Path path = dummy.getNavigation().getPath();
        walked &= path != null && path.getNodeCount() == 3 && path.getTarget().equals(BlockPos.of(cells[2])) && path.canReach()
                && path.getEndNode() != null && path.getEndNode().asBlockPos().equals(BlockPos.of(cells[2]))
                && control.pathNext(db) == path.getNextNodeIndex();
        control.speed(db, 0.5);
        walked &= !control.done(db);
        control.stop(db);
        walked &= control.done(db) && dummy.getNavigation().isDone() && control.pathNext(db) == 0;
        control.want(db, cx + 0.5, cy, cz + 0.25, 0.7);
        net.minecraft.world.entity.ai.control.MoveControl mc = dummy.getMoveControl();
        walked &= mc.hasWanted() && mc.getWantedX() == cx + 0.5 && mc.getWantedY() == cy && mc.getWantedZ() == cz + 0.25 && mc.getSpeedModifier() == 0.7
                && !control.stuck(db);
        check.check("entityview: BodyControl walks the cells as the game's path, stops it, sets the MoveControl's point", walked);
        // BodyControl's turn: each the game's setter, read back by the Body and the game's getters; the game's
        // MoveControl never turned to a path, face nothing to it; lookAt sets the LookControl's point
        control.yRot(db, 21F);
        control.yHeadRot(db, -33F);
        control.xRot(db, 17F);
        control.yBodyRot(db, 23F);
        boolean turnSet = db.yRot() == 21F && dummy.getYRot() == 21F && db.yHeadRot() == -33F && dummy.getYHeadRot() == -33F
                && db.xRot() == 17F && dummy.getXRot() == 17F && dummy.yBodyRot == 23F && !control.turned(db);
        control.face(db, 21F);
        control.lookAt(db, cx + 0.5, cy + 1.25, cz + 5.5, 10F, 20F);
        net.minecraft.world.entity.ai.control.LookControl lc = dummy.getLookControl();
        turnSet &= lc.getWantedX() == cx + 0.5 && lc.getWantedY() == cy + 1.25 && lc.getWantedZ() == cz + 5.5;
        check.check("entityview: BodyControl turns the body, head and look by the game's setters, the Body reads them back", turnSet);
        // BodyControl.place: the game's setPos on a mob and on what is no mob (the arrow); the Body reads the place and
        // the box there at once, as the game's getters do; each put back after
        boolean placed = true;
        for (Entity e : List.of(dummy, arrow)) {
            Body eb = EntityBody.of(e);
            double x0 = e.getX(), y0 = e.getY(), z0 = e.getZ();
            control.place(eb, x0 + 0.75, y0 + 0.5, z0 - 0.25);
            double[] box = new double[6];
            eb.box(box);
            net.minecraft.world.phys.AABB bb = e.getBoundingBox();
            placed &= eb.x() == x0 + 0.75 && e.getX() == x0 + 0.75 && eb.y() == y0 + 0.5 && e.getY() == y0 + 0.5 && eb.z() == z0 - 0.25 && e.getZ() == z0 - 0.25
                    && box[0] == bb.minX && box[1] == bb.minY && box[2] == bb.minZ && box[3] == bb.maxX && box[4] == bb.maxY && box[5] == bb.maxZ
                    && bb.minY == y0 + 0.5;
            same("placed by BodyControl: " + name(e), e);
            // BodyControl.oldPosAndRot: the game's setOldPosAndRot, the place and turn a tick ago those it has now
            float xr0 = e.getXRot(), yr0 = e.getYRot();
            e.setXRot(12.5F);
            e.setYRot(-33F);
            boolean slid = e.xo != e.getX() || e.yo != e.getY() || e.zo != e.getZ() || e.xRotO != e.getXRot() || e.yRotO != e.getYRot();
            control.oldPosAndRot(eb);
            placed &= slid && e.xo == e.getX() && e.yo == e.getY() && e.zo == e.getZ() && e.xOld == e.getX() && e.yOld == e.getY() && e.zOld == e.getZ()
                    && e.xRotO == 12.5F && e.yRotO == -33F && eb.x() == x0 + 0.75 && eb.y() == y0 + 0.5 && eb.z() == z0 - 0.25;
            control.place(eb, x0, y0, z0);
            e.setXRot(xr0);
            e.setYRot(yr0);
            control.oldPosAndRot(eb);
            placed &= eb.x() == x0 && e.getX() == x0;
        }
        check.check("entityview: BodyControl.place is the game's setPos, on a mob and on an arrow; the Body reads the place and its box at once;"
                + " oldPosAndRot the game's setOldPosAndRot", placed);
        spawnPlaces();
        worldReads();
        groundAlike();
        // ItemTable: the item in hand by its number is the registry's id, the same String each time; air 0; no item for
        // a number none has
        acup.gunfeel.host.ItemTable items = CoreServices.load(acup.gunfeel.host.ItemTable.class, acup.gunfeel.host.ItemTable.MISSING);
        net.minecraft.world.item.ItemStack before = dummy.getMainHandItem();
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        int stick = db.held(Body.MAIN_HAND);
        String name = items.name(stick);
        boolean named = name.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.STICK).toString())
                && name.equals("minecraft:stick") && items.name(stick) == name && items.name(acup.gunfeel.host.ItemTable.AIR).equals("minecraft:air");
        try {
            items.name(Integer.MAX_VALUE);
            named = false;
        } catch (IllegalArgumentException e) {
            // none has it
        }
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, before);
        check.check("entityview: ItemTable names the item in hand by its number as the registry does, the same String each time", named);
        // Body.worn: each armour slot's item by its number, named by ItemTable as the registry does (a piece in a slot of
        // another kind too, NTM's chestplate); an empty slot and a stack of none 0; no Body.worn on an arrow
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
        net.minecraft.world.item.ItemStack[] dressed = new net.minecraft.world.item.ItemStack[4];
        for (int i = 0; i < 4; i++) dressed[i] = dummy.getItemBySlot(slots[i]);
        net.minecraft.world.item.Item ntmPlate = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("hbm", "steel_plate"));
        net.minecraft.world.item.ItemStack none = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS);
        none.setCount(0);
        String[] want = {"minecraft:diamond_boots", "hbm:steel_plate", "minecraft:air", "minecraft:air"};
        net.minecraft.world.item.ItemStack[] put = {new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS), new net.minecraft.world.item.ItemStack(ntmPlate),
                net.minecraft.world.item.ItemStack.EMPTY, none};
        boolean worn = ntmPlate != net.minecraft.world.item.Items.AIR;
        for (int i = 0; i < 4; i++) dummy.setItemSlot(slots[i], put[i]);
        for (int i = 0; i < 4; i++) {
            int n = db.worn(i);
            worn &= items.name(n).equals(want[i]) && (n == acup.gunfeel.host.ItemTable.AIR) == (i >= 2)
                    && items.name(n).equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(dummy.getItemBySlot(slots[i]).getItem()).toString());
        }
        worn &= db.worn(Body.HEAD) != db.held(Body.MAIN_HAND) && Body.HEAD == 0 && Body.FEET == 3;
        try {
            EntityBody.of(arrow).worn(Body.CHEST);
            worn = false;
        } catch (RuntimeException e) {
            // the living only
        }
        for (int i = 0; i < 4; i++) dummy.setItemSlot(slots[i], dressed[i]);
        check.check("entityview: Body.worn is the item in each armour slot by its number, an empty slot and a stack of none air; an arrow has none", worn);
        roles();
        removed(view);
        dimension(view);
        check.out(String.format(Locale.ROOT, "     entityview: %d differences from the game's getters%s", wrong.size(),
                wrong.isEmpty() ? "" : ": " + String.join("; ", wrong.subList(0, Math.min(12, wrong.size())))));
        check.check("entityview: every Body method is the entity's getter", wrong.isEmpty());
        arrow.discard();
        deep.discard();
        ford.discard();
        level.getScoreboard().removePlayerTeam(level.getScoreboard().getPlayerTeam(TEAM));
        level.setChunkForced(X >> 4, Z >> 4, false);
        return true;
    }

    /**
     * core's SpawnPlace against the game's code it was moved from (AiSpawn.place as it was, below), on this level: from
     * the same seed, over the floor, at its edge and high in the air, for one, four and nine mobs, each mob put the same
     * way to the bit (the place, its turns, free or not)
     */
    private void spawnPlaces() {
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_test_dummy"));
        Vec3[] points = {new Vec3(X + 0.5, y + 1, Z + 0.5), new Vec3(X + 4.5, y + 1.3, Z - 3.5), new Vec3(X + 0.5, y + 24, Z + 0.5)};
        int tried = 0, same = 0, free = 0;
        for (Vec3 at : points)
            for (int count : new int[] {1, 4, 9})
                for (long seed = 1; seed <= 12; seed++) {
                    Mob was = (Mob) type.create(level, EntitySpawnReason.COMMAND), now = (Mob) type.create(level, EntitySpawnReason.COMMAND);
                    // the same start (a mob is made turned a random way): one never put keeps it
                    for (Mob m : new Mob[] {was, now}) {
                        m.setYRot(0);
                        m.setYHeadRot(0);
                        m.setYBodyRot(0);
                    }
                    boolean a = gamePlace(level, was, at, net.minecraft.util.RandomSource.create(seed), count);
                    boolean b = SpawnPlace.place(acup.gunfeel.Wiring.world(level), EntityBody.of(now), at.x, at.y, at.z,
                            acup.gunfeel.GameRandoms.of(net.minecraft.util.RandomSource.create(seed)), count);
                    tried++;
                    if (a) free++;
                    if (a == b && was.getX() == now.getX() && was.getY() == now.getY() && was.getZ() == now.getZ() && was.getYRot() == now.getYRot()
                            && was.getYHeadRot() == now.getYHeadRot() && was.yBodyRot == now.yBodyRot) same++;
                    else if (tried - same <= 3) check.out(String.format(Locale.ROOT, "     entityview: unlike at %s count %d seed %d: game %b %.4f %.4f %.4f %.3f/%.3f/%.3f, core %b %.4f %.4f %.4f %.3f/%.3f/%.3f", at, count, seed,
                            a, was.getX(), was.getY(), was.getZ(), was.getYRot(), was.getYHeadRot(), was.yBodyRot, b, now.getX(), now.getY(), now.getZ(), now.getYRot(), now.getYHeadRot(), now.yBodyRot));
                    was.discard();
                    now.discard();
                }
        check.out(String.format(Locale.ROOT, "     entityview: SpawnPlace and the game's code: %d of %d alike, %d of them free", same, tried, free));
        check.check("entityview: SpawnPlace puts a mob as AiSpawn's own code did, to the bit, from the same seed", same == tried && free > 0 && free < tried);
    }

    /**
     * WorldView's tops, chunks and lowest y as the game's own (every heightmap, by the stand's floor and off it; a kind
     * the game has not throws), and the water's port (LevelFluids, StaffGround's liquids) as getFluidState: none where
     * there is none, water where the game's water tag is, on a source, flowing water, lava and a slab with water in it
     */
    private void worldReads() {
        acup.gunfeel.host.WorldView w = acup.gunfeel.Wiring.world(level);
        var kinds = net.minecraft.world.level.levelgen.Heightmap.Types.values();
        boolean tops = kinds.length == 6;
        for (int[] c : new int[][] {{X, Z}, {X + 3, Z - 2}, {X - 40, Z + 25}})
            for (int k = 0; k < kinds.length; k++) tops &= w.height(c[0], c[1], k) == level.getHeight(kinds[k], c[0], c[1]);
        for (int k : new int[] {-1, kinds.length}) {
            try {
                w.height(X, Z, k);
                tops = false;
            } catch (IllegalArgumentException e) {
                // the game has no such heightmap
            }
        }
        tops &= w.hasChunk(X >> 4, Z >> 4) == level.hasChunk(X >> 4, Z >> 4) && w.hasChunk(X >> 4, Z >> 4)
                && w.hasChunk(100_000 >> 4, 100_000 >> 4) == level.hasChunk(100_000 >> 4, 100_000 >> 4) && !w.hasChunk(100_000 >> 4, 100_000 >> 4)
                && w.minY() == level.getMinY();
        check.check("entityview: WorldView's tops by every heightmap, its chunks loaded and its lowest y are the game's", tops);
        // a row of liquids on the floor, each alone (no updates: none flows meanwhile), then air again
        var water = Blocks.WATER.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState[] row = {water, water.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3),
                Blocks.LAVA.defaultBlockState(), Blocks.OAK_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true),
                Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.KELP_PLANT.defaultBlockState()};
        var fluids = acup.gunfeel.water.LevelFluids.of(level);
        boolean same = true, fluidKinds = true;
        StringBuilder seen = new StringBuilder(), kind = new StringBuilder();
        for (int i = 0; i < row.length; i++) {
            BlockPos p = new BlockPos(X - 4 + i, y + 1, Z + 4);
            level.setBlock(p, row[i], 2 | 16);
            var fs = level.getFluidState(p);
            var cell = fluids.at(p.getX(), p.getY(), p.getZ());
            boolean empty = cell == null, wet = cell != null && cell.liquid() == acup.gunfeel.water.LiquidEvents.Liquid.WATER;
            same &= empty == fs.isEmpty() && wet == fs.is(net.minecraft.tags.FluidTags.WATER);
            if (i < 6) seen.append(i == 0 ? "" : ", ").append(empty ? "none" : cell.liquid());
            // BlockTable.fluidKind and WorldView.collisionEmpty by the number the world gives here
            int n = w.state(p.getX(), p.getY(), p.getZ());
            int fk = w.fluidKind(n);
            boolean ce = w.collisionEmpty(n, p.getX(), p.getY(), p.getZ());
            fluidKinds &= fk == (fs.is(net.minecraft.tags.FluidTags.WATER) ? acup.gunfeel.host.BlockTable.WATER_FLUID
                    : fs.isEmpty() ? acup.gunfeel.host.BlockTable.NO_FLUID : acup.gunfeel.host.BlockTable.OTHER_FLUID)
                    && ce == level.getBlockState(p).getCollisionShape(level, p).isEmpty();
            kind.append(i == 0 ? "" : ", ").append(fk).append(ce ? " empty" : " solid");
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        check.out("     entityview: fluidKind and collisionEmpty on those and kelp: " + kind);
        check.check("entityview: BlockTable.fluidKind is getFluidState (water tag, empty, other) and WorldView.collisionEmpty the game's empty collision, by the state's number",
                fluidKinds && kind.toString().equals("1 empty, 1 empty, 2 empty, 1 solid, 0 empty, 0 solid, 1 empty"));
        check.out("     entityview: the water's port on a source, flowing water, lava, a waterlogged slab, air, stone: " + seen);
        check.check("entityview: LevelFluids.at is getFluidState: none where it is empty, water where the game's water tag is", same
                && seen.toString().equals("WATER, WATER, LAVA, WATER, none, none"));
    }

    /** Body.eyeInWater on the land, to the waist on the ford and deep in the river: the game's isEyeInFluid(WATER) */
    private void inWater() {
        same("deep in the river: dummy", deep);
        same("on the ford: dummy", ford);
        Body d = EntityBody.of(deep), f = EntityBody.of(ford), l = EntityBody.of(dummy);
        check.out(String.format(Locale.ROOT, "     entityview: in water / eyes in water: deep %b/%b, ford %b/%b, land %b/%b", d.inWater(), d.eyeInWater(),
                f.inWater(), f.eyeInWater(), l.inWater(), l.eyeInWater()));
        check.check("entityview: Body.eyeInWater is the game's isEyeInFluid(WATER): under deep in the river, out on the ford and on land",
                d.inWater() && d.eyeInWater() && f.inWater() && !f.eyeInWater() && !l.inWater() && !l.eyeInWater());
        // AiWater.swims on them: the eyes-under answer the stages' swimmers do not give
        boolean deepSwims = AiWater.swims(deep), fordSwims = AiWater.swims(ford), landSwims = AiWater.swims(dummy);
        check.check("water: deep in the river it swims (its eyes under), on the ford and on land not", deepSwims && !fordSwims && !landSwims);
    }

    /** the staff's ground (StaffGround) checked over a river east of the floor: RX its middle line, its banks' top y */
    private static final int RX = X + 24, GROUND = 12;

    /**
     * Stone ground over GROUND blocks each way of (RX, Z), its top at y; a river along z at RX - 1 to RX + 1, two blocks of
     * water (y and y - 1) but a ford at Z + 3 (y only); stone towers on the bank, 4 high at RX - 6 (more than a sleeping
     * soldier climbs a step) and 3 high at RX + 6; the tactical map wanted over it all. No updates: the water stays put.
     */
    private void river() {
        for (int cx = (RX - GROUND - 1) >> 4; cx <= (RX + GROUND + 1) >> 4; cx++)
            for (int cz = (Z - GROUND - 1) >> 4; cz <= (Z + GROUND + 1) >> 4; cz++) level.setChunkForced(cx, cz, true);
        var stone = Blocks.STONE.defaultBlockState();
        var water = Blocks.WATER.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        for (int x = RX - GROUND; x <= RX + GROUND; x++)
            for (int z = Z - GROUND; z <= Z + GROUND; z++) {
                boolean river = Math.abs(x - RX) <= 1, ford = river && z == Z + 3;
                int tower = x == RX - 6 && Math.abs(z - Z + 5) <= 1 ? 4 : x == RX + 6 && Math.abs(z - Z - 6) <= 1 ? 3 : 0;
                level.setBlock(new BlockPos(x, y - 2, z), stone, 2 | 16);
                level.setBlock(new BlockPos(x, y - 1, z), river && !ford ? water : stone, 2 | 16);
                level.setBlock(new BlockPos(x, y, z), river ? water : stone, 2 | 16);
                for (int up = 1; up <= 6; up++) level.setBlock(new BlockPos(x, y + up, z), up <= tower ? stone : air, 2 | 16);
            }
        TacticalMap.of(level).want(RX, y + 1, Z, GROUND - 4, 3);
    }

    /**
     * StaffGround's detour and stand against AiCommander's own former code (d927fbe, below), on the river: detour from
     * starts all over it to points across the river, along the bank and back on dry ground, its way the same block for
     * block (or null alike); stand over every column round the river, at three heights of the soldier's own, by the map
     * as far as it is built now (built cells and not yet built alike)
     */
    private void groundAlike() {
        acup.gunfeel.host.WorldView w = acup.gunfeel.Wiring.world(level);
        var fluids = acup.gunfeel.water.LevelFluids.of(level);
        TacticalMap map = TacticalMap.of(level);
        int ways = 0, nulls = 0, detours = 0, alike = 0, edge = 0;
        for (int sx = RX - 10; sx <= RX + 10; sx += 2)
            for (int sz = Z - 10; sz <= Z + 10; sz += 4) {
                int y0 = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                for (int r = (sx - AiCommander.DETOUR) >> 4; r <= (sx + AiCommander.DETOUR) >> 4; r++)
                    for (int q = (sz - AiCommander.DETOUR) >> 4; q <= (sz + AiCommander.DETOUR) >> 4; q++)
                        if (!level.hasChunk(r, q)) {
                            edge++;
                            r = Integer.MAX_VALUE - 1;
                            break;
                        }
                for (double[] to : new double[][] {{RX + 20.5, sz + 0.5}, {sx + 0.5, Z + 20.5}, {RX - 20.5, sz + 0.5}}) {
                    long[] was = gameDetour(level, sx, sz, y0, to[0], to[1]);
                    long[] now = StaffGround.detour(w, fluids, sx, sz, y0, to[0], to[1]);
                    detours++;
                    if (java.util.Arrays.equals(was, now)) alike++;
                    if (was == null) nulls++;
                    else ways++;
                }
            }
        // at the edge of the loaded chunks east of the floor (the first one not loaded, the one before it loaded): from
        // its last loaded blocks to points round them
        int border = Integer.MIN_VALUE;
        for (int cx = (X >> 4) + 1; cx < (X >> 4) + 400 && border == Integer.MIN_VALUE; cx++)
            if (!level.hasChunk(cx, Z >> 4) && level.hasChunk(cx - 1, Z >> 4)) border = cx << 4;
        boolean lone = border != Integer.MIN_VALUE;
        int[][] edges = {{border - 1, Z}, {border - 3, Z + 5}, {border - 8, Z - 6}, {border - 12, Z + 2}, {border - 1, Z - 11}};
        if (lone)
            for (int[] e : edges) {
                int y0 = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, e[0], e[1]);
                edge++;
                for (double[] to : new double[][] {{e[0] + 20.5, e[1] + 0.5}, {e[0] - 20.5, e[1] + 3.5}, {e[0] + 0.5, e[1] + 20.5}, {e[0] + 4.5, e[1] - 20.5}}) {
                    long[] was = gameDetour(level, e[0], e[1], y0, to[0], to[1]);
                    long[] now = StaffGround.detour(w, fluids, e[0], e[1], y0, to[0], to[1]);
                    detours++;
                    if (java.util.Arrays.equals(was, now)) alike++;
                    if (was == null) nulls++;
                    else ways++;
                }
            }
        check.out(String.format(Locale.ROOT, "     entityview: StaffGround.detour and AiCommander's own: %d of %d alike, %d of them a way, %d none; %d starts with a chunk not loaded in reach",
                alike, detours, ways, nulls, edge));
        check.check("entityview: StaffGround.detour finds AiCommander's own way round the river, block for block", alike == detours && ways > 0 && nulls > 0 && lone);
        int stands = 0, standAlike = 0, cells = 0, tops = 0, none = 0;
        for (int bx = RX - 10; bx <= RX + 10; bx++)
            for (int bz = Z - 10; bz <= Z + 10; bz++)
                for (int own : new int[] {y + 1, y + 5, y - 3}) {
                    long was = gameStand(level, bx, bz, own), now = StaffGround.stand(w, map, bx, bz, own);
                    stands++;
                    if (was == now) standAlike++;
                    if (was == Long.MIN_VALUE) none++;
                    else if (map.cellsAt(bx, BlockPos.getY(was), bz) == null) tops++;
                    else cells++;
                }
        // at the lone chunk's edges: the columns beside it not loaded
        if (lone)
            for (int[] e : edges)
                for (int own : new int[] {0, 64, 200}) {
                    long was = gameStand(level, e[0], e[1], own), now = StaffGround.stand(w, map, e[0], e[1], own);
                    stands++;
                    if (was == now) standAlike++;
                    if (was == Long.MIN_VALUE) none++;
                    else tops++;
                }
        for (int cx = (RX - GROUND - 1) >> 4; cx <= (RX + GROUND + 1) >> 4; cx++)
            for (int cz = (Z - GROUND - 1) >> 4; cz <= (Z + GROUND + 1) >> 4; cz++) level.setChunkForced(cx, cz, false);
        check.out(String.format(Locale.ROOT, "     entityview: StaffGround.stand and AiCommander's own: %d of %d alike (%d a cell, %d the top where the map is not built, %d none)",
                standAlike, stands, cells, tops, none));
        check.check("entityview: StaffGround.stand picks AiCommander's own cell to stand in", standAlike == stands && cells > 0);
    }

    private static long @org.jspecify.annotations.Nullable [] gameDetour(ServerLevel level, int x0, int z0, int y0, double tx, double tz) {
        int side = AiCommander.DETOUR * 2 + 1;
        int[] from = new int[side * side], ys = new int[side * side];
        java.util.Arrays.fill(from, -2);
        int start = AiCommander.DETOUR * side + AiCommander.DETOUR;
        from[start] = -1;
        ys[start] = y0;
        int[] queue = new int[side * side];
        int head = 0, tail = 0, best = start;
        queue[tail++] = start;
        double bestD = Math.hypot(x0 + 0.5 - tx, z0 + 0.5 - tz);
        double startD = bestD;
        while (head < tail) {
            int c = queue[head++];
            int cx = c % side, cz = c / side;
            for (int d = 0; d < 4; d++) {
                int nx = cx + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = cz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= side || nz >= side) continue;
                int n = nz * side + nx;
                if (from[n] != -2) continue;
                int bx = x0 + nx - AiCommander.DETOUR, bz = z0 + nz - AiCommander.DETOUR;
                from[n] = -3;
                if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
                int ny = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                if (Math.abs(ny - ys[c]) > AiCommander.DRIFT_CLIMB) continue;
                var fluid = level.getFluidState(new BlockPos(bx, ny - 1, bz));
                if (!fluid.isEmpty() && (!fluid.is(net.minecraft.tags.FluidTags.WATER) || !level.getFluidState(new BlockPos(bx, ny - 2, bz)).isEmpty())) continue;
                from[n] = c;
                ys[n] = ny;
                queue[tail++] = n;
                double dd = Math.hypot(bx + 0.5 - tx, bz + 0.5 - tz);
                if (dd < bestD) {
                    bestD = dd;
                    best = n;
                }
            }
        }
        if (best == start || startD - bestD < 2) return null;
        int len = 0;
        for (int c = best; c != start; c = from[c]) len++;
        long[] path = new long[len];
        for (int c = best, i = len - 1; c != start; c = from[c], i--)
            path[i] = (long) (x0 + c % side - AiCommander.DETOUR) << 32 | (z0 + c / side - AiCommander.DETOUR) & 0xFFFFFFFFL;
        return path;
    }

    private static long gameStand(ServerLevel level, int bx, int bz, int ownY) {
        TacticalMap map = TacticalMap.of(level);
        int top0 = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        boolean unknown = false;
        // at about its own height (a step up or down: a house's floor, the ground round a wall) the nearest across;
        // else the nearest across at any height (a hill's top), nearest its own height
        long near = Long.MIN_VALUE, any = Long.MIN_VALUE;
        double nearD = Double.MAX_VALUE, anyD = Double.MAX_VALUE;
        for (int dx = -AiCommander.SNAP; dx <= AiCommander.SNAP; dx++)
            for (int dz = -AiCommander.SNAP; dz <= AiCommander.SNAP; dz++) {
                int x = bx + dx, z = bz + dz;
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int top = dx == 0 && dz == 0 ? top0 : level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                double across = dx * dx + dz * dz;
                for (int y = top, low = Math.max(level.getMinY(), Math.min(top, ownY) - AiCommander.DOWN); y >= low; y--) {
                    SectionCells c = map.cellsAt(x, y, z);
                    if (c == null) {
                        unknown = true;
                        break;
                    }
                    if (c.find(x & 15, y & 15, z & 15) < 0) continue;
                    int dy = Math.abs(y - ownY);
                    if (dy <= AiCommander.LEVEL && across < nearD) {
                        nearD = across;
                        near = BlockPos.asLong(x, y, z);
                    }
                    double d = across * 1000 + dy;
                    if (d < anyD) {
                        anyD = d;
                        any = BlockPos.asLong(x, y, z);
                    }
                }
            }
        if (near != Long.MIN_VALUE) return near;
        if (any != Long.MIN_VALUE) return any;
        return unknown ? BlockPos.asLong(bx, top0, bz) : Long.MIN_VALUE;
    }

    /** AiSpawn.place as it was before core's SpawnPlace (589b844), for the comparison above */
    private static boolean gamePlace(ServerLevel level, Mob mob, Vec3 at, net.minecraft.util.RandomSource rng, int count) {
        double reach = 2 + Math.sqrt(count) * 1.5;
        for (int attempt = 0; attempt <= 16; attempt++) {
            double a = rng.nextDouble() * Math.PI * 2, r = attempt == 16 ? 0 : 1.5 + rng.nextDouble() * reach;
            double x = Math.floor(at.x + Math.cos(a) * r) + 0.5, z = Math.floor(at.z + Math.sin(a) * r) + 0.5;
            for (int dy = 3; dy >= -4; dy--) {
                BlockPos feet = BlockPos.containing(x, at.y + dy, z);
                if (level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) continue;
                mob.setPos(x, feet.getY(), z);
                float yaw = rng.nextFloat() * 360F;
                mob.setYRot(yaw);
                mob.setYHeadRot(yaw);
                mob.setYBodyRot(yaw);
                if (level.noCollision(mob)) return true;
            }
        }
        return false;
    }

    private static String name(Entity e) {
        return e instanceof Mob ? "dummy" : e instanceof LivingEntity ? "stand" : "arrow";
    }

    private void eq(String what, Object body, Object game) {
        if (!Objects.equals(body, game)) wrong.add(what + " " + body + " vs " + game);
    }

    private void eq3(String what, double[] body, Vec3 game) {
        if (body[0] != game.x || body[1] != game.y || body[2] != game.z) wrong.add(what + " " + body[0] + "," + body[1] + "," + body[2] + " vs " + game);
    }

    /** every Body method against the entity's getter, now */
    private void same(String at, Entity e) {
        Body b = EntityBody.of(e);
        String w = at + ": ";
        eq(w + "id", b.id(), e.getId());
        eq(w + "typeNumber", b.typeNumber(), EntityBody.typeNumber(e.getType()));
        eq(w + "age", b.age(), e.tickCount);
        eq(w + "profileName", b.profileName(), e instanceof net.minecraft.world.entity.player.Player p ? p.getGameProfile().name() : null);
        eq(w + "uuid", b.uuid(), e.getUUID());
        eq(w + "living", b.living(), e instanceof LivingEntity);
        eq(w + "player", b.player(), e instanceof net.minecraft.world.entity.player.Player);
        eq(w + "x", b.x(), e.getX());
        eq(w + "y", b.y(), e.getY());
        eq(w + "z", b.z(), e.getZ());
        eq(w + "blockX", b.blockX(), e.blockPosition().getX());
        eq(w + "blockY", b.blockY(), e.blockPosition().getY());
        eq(w + "blockZ", b.blockZ(), e.blockPosition().getZ());
        eq(w + "bbHeight", b.bbHeight(), e.getBbHeight());
        eq(w + "eyeHeight", b.eyeHeight(), e.getEyeHeight());
        eq(w + "eyeHeight stand", b.eyeHeight(Stance.STAND), e.getDimensions(Pose.STANDING).eyeHeight());
        eq(w + "eyeHeight crouch", b.eyeHeight(Stance.CROUCH), e.getDimensions(Pose.CROUCHING).eyeHeight());
        eq(w + "height stand", b.height(Stance.STAND), e.getDimensions(Pose.STANDING).height());
        eq(w + "height crouch", b.height(Stance.CROUCH), e.getDimensions(Pose.CROUCHING).height());
        eq(w + "eyeHeight prone", b.eyeHeight(Stance.PRONE), e.getDimensions(Pose.SWIMMING).eyeHeight());
        eq(w + "height prone", b.height(Stance.PRONE), e.getDimensions(Pose.SWIMMING).height());
        Pose pose = e.getPose();
        eq(w + "stance", b.stance(), pose == Pose.STANDING ? Stance.STAND : pose == Pose.CROUCHING ? Stance.CROUCH : pose == Pose.SWIMMING ? Stance.PRONE : (byte) -1);
        double[] tb = new double[6];
        b.typeBox(tb);
        AABB type = e.getType().getDimensions().makeBoundingBox(e.position());
        if (tb[0] != type.minX || tb[1] != type.minY || tb[2] != type.minZ || tb[3] != type.maxX || tb[4] != type.maxY || tb[5] != type.maxZ) wrong.add(w + "typeBox");
        double[] o = new double[6];
        b.eye(o);
        eq3(w + "eye", o, e.getEyePosition());
        b.look(o);
        eq3(w + "look", o, e.getLookAngle());
        b.view(0.5F, o);
        eq3(w + "view", o, e.getViewVector(0.5F));
        b.motion(o);
        eq3(w + "motion", o, e.getDeltaMovement());
        b.lastSpeed(o);
        eq3(w + "lastSpeed", o, ((EntityAccess) e).gunfeel$lastKnownSpeed());
        b.box(o);
        AABB box = e.getBoundingBox();
        if (o[0] != box.minX || o[1] != box.minY || o[2] != box.minZ || o[3] != box.maxX || o[4] != box.maxY || o[5] != box.maxZ) wrong.add(w + "box");
        eq(w + "yRot", b.yRot(), e.getYRot());
        eq(w + "yHeadRot", b.yHeadRot(), e.getYHeadRot());
        eq(w + "xRot", b.xRot(), e.getXRot());
        eq(w + "onGround", b.onGround(), e.onGround());
        eq(w + "inWater", b.inWater(), e.isInWater());
        eq(w + "eyeInWater", b.eyeInWater(), e.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
        eq(w + "passenger", b.passenger(), e.isPassenger());
        // the living spread's reads (Spread): the known speed (not lastSpeed), crawling (not lying), a player's flight
        b.knownSpeed(o);
        eq3(w + "knownSpeed", o, e.getKnownSpeed());
        eq(w + "crawling", b.crawling(), e.isVisuallyCrawling());
        eq(w + "flying", b.flying(), e instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().flying);
        // the same generator: from one seed, one number through the Body, the same straight from the entity
        e.getRandom().setSeed(20261120L);
        float r = b.random().nextFloat();
        e.getRandom().setSeed(20261120L);
        eq(w + "random", r, e.getRandom().nextFloat());
        eq(w + "crouching", b.crouching(), e.getPose() == Pose.CROUCHING);
        eq(w + "poseName", b.poseName(), String.valueOf(e.getPose()));
        eq(w + "sprinting", b.sprinting(), e.isSprinting());
        eq(w + "alive", b.alive(), e.isAlive());
        eq(w + "removed", b.removed(), e.isRemoved());
        eq(w + "spectator", b.spectator(), e instanceof net.minecraft.world.entity.player.Player p && p.isSpectator());
        eq(w + "creative", b.creative(), e instanceof net.minecraft.world.entity.player.Player p && p.isCreative());
        eq(w + "team", b.team(), e.getTeam() == null ? null : e.getTeam().getName());
        eq(w + "tagged", b.tagged(AiBots.TARGET_TAG), e.entityTags().contains(AiBots.TARGET_TAG));
        eq(w + "tagged gunfeel_check", b.tagged("gunfeel_check"), e.entityTags().contains("gunfeel_check"));
        if (b.level() != e.level()) wrong.add(w + "level");
        if (e instanceof LivingEntity le) {
            eq(w + "yBodyRot", b.yBodyRot(), le.yBodyRot);
            eq(w + "health", b.health(), le.getHealth());
            eq(w + "lastHurtTime", b.lastHurtTime(), le.getLastHurtByMobTimestamp());
            eq(w + "maxHealth", b.maxHealth(), le.getMaxHealth());
            eq(w + "climbing", b.climbing(), le.onClimbable());
            eq(w + "fallFlying", b.fallFlying(), le.isFallFlying());
            eq(w + "sleeping", b.sleeping(), le.isSleeping());
            eq(w + "lying", b.lying(), Prone.lying(le));
            eq(w + "speed", b.speed(), le.getAttributeValue(Attributes.MOVEMENT_SPEED));
            var regen = le.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
            var res = le.getEffect(net.minecraft.world.effect.MobEffects.RESISTANCE);
            eq(w + "regeneration", b.effectAmplifier(Body.EFFECT_REGENERATION), regen == null ? -1 : regen.getAmplifier());
            eq(w + "resistance", b.effectAmplifier(Body.EFFECT_RESISTANCE), res == null ? -1 : res.getAmplifier());
        }
        if (e instanceof Mob m) eq(w + "leftHanded", b.leftHanded(), m.isLeftHanded());
    }

    private void commanderPorts() {
        var a = acup.gunfeel.Wiring.world(level).random();
        var b = acup.gunfeel.Wiring.world(level).random();
        level.getRandom().setSeed(783L);
        int r1 = a.nextInt(41), r2 = b.nextInt(41), r3 = a.nextInt(41);
        level.getRandom().setSeed(783L);
        check.check("commander ports: two world wrappers draw from the level's one sequence",
                r1 == level.getRandom().nextInt(41) && r2 == level.getRandom().nextInt(41) && r3 == level.getRandom().nextInt(41));
        dummy.setLastHurtByMob(stand);
        Body body = EntityBody.of(dummy);
        float bodyYaw = dummy.yBodyRot;
        dummy.yBodyRot = 37F;
        check.check("lean ports: body yaw is read live", body.yBodyRot() == dummy.yBodyRot && body.yBodyRot() == 37F);
        dummy.yBodyRot = bodyYaw;
        LivingEntity credited = dummy.getKillCredit();
        check.check("commander ports: last attacker and kill credit keep the entity's one Body",
                body.lastHurtBy() == EntityBody.of(stand) && body.lastHurtBy() == body.lastHurtBy()
                && body.killCredit() == (credited == null ? null : EntityBody.of(credited)));
        check.check("medic ports: age and last attacker timestamp are the entity's reads",
                body.age() == dummy.tickCount && body.lastHurtTime() == dummy.getLastHurtByMobTimestamp());
        dummy.setLastHurtByMob(null);
        BodyControl c = CoreServices.load(BodyControl.class, BodyControl.MISSING);
        boolean ok = true;
        for (Entity e : List.of(dummy, arrow)) {
            Body eb = EntityBody.of(e);
            double x = e.getX(), yy = e.getY(), z = e.getZ();
            float yaw = e.getYRot(), pitch = e.getXRot();
            c.snap(eb, x + 2, yy + 1, z - 3, 35F, 17F);
            ok &= eb.x() == x + 2 && eb.y() == yy + 1 && eb.z() == z - 3 && eb.yRot() == 35F && eb.xRot() == 17F
                    && e.xo == eb.x() && e.yo == eb.y() && e.zo == eb.z();
            c.snap(eb, x, yy, z, yaw, pitch);
        }
        check.check("commander ports: snap sets position, turn and old position as Entity.snapTo", ok);
        var fluids = acup.gunfeel.Wiring.liquids(level);
        ok = true;
        for (int x = RX - GROUND; x <= RX + GROUND; x++) for (int z = Z - GROUND; z <= Z + GROUND; z++) {
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            var fs = level.getFluidState(new BlockPos(x, top - 1, z));
            boolean was = !fs.isEmpty() && (!fs.is(net.minecraft.tags.FluidTags.WATER) || !level.getFluidState(new BlockPos(x, top - 2, z)).isEmpty());
            var f = fluids.at(x, top - 1, z);
            boolean now = f != null && (f.liquid() != acup.gunfeel.water.LiquidEvents.Liquid.WATER || fluids.at(x, top - 2, z) != null);
            ok &= now == was;
        }
        check.check("commander ports: drift's deep liquid test is the game's former expression", ok);
    }

    private void oneBody(EntityView view) {
        boolean ok = true;
        for (Entity e : List.of(dummy, stand, arrow)) {
            Body b = view.byId(e.getId());
            ok &= b != null && b == view.byId(e.getId()) && b == EntityBody.of(e) && b.id() == e.getId();
        }
        check.check("entityview: one Body an entity, the same each time, its number the entity's", ok);
        check.check("entityview: no Body by a number no entity has", view.byId(Integer.MIN_VALUE) == null);
        check.check("entityview: the dummy's team is its Body's", TEAM.equals(EntityBody.of(dummy).team()) && EntityBody.of(stand).team() == null);
    }

    private void near(EntityView view) {
        AABB box = new AABB(X - 4, y - 1, Z - 4, X + 5, y + 5, Z + 5);
        boolean ok = true;
        int[] kinds = {EntityView.LIVING, EntityView.MOB, EntityView.PROJECTILE};
        List<Class<? extends Entity>> classes = List.of(LivingEntity.class, Mob.class, Projectile.class);
        StringBuilder counts = new StringBuilder();
        for (int k = 0; k < kinds.length; k++) {
            List<? extends Entity> game = level.getEntitiesOfClass(classes.get(k), box);
            Body[] out = new Body[game.size() + 3];
            int n = view.near(kinds[k], box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, out);
            ok &= n == game.size();
            for (int i = 0; i < Math.min(n, game.size()); i++) ok &= out[i] == EntityBody.of(game.get(i));
            if (!game.isEmpty()) ok &= view.near(kinds[k], box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, new Body[game.size() - 1]) == -game.size();
            counts.append(' ').append(game.size());
        }
        check.out("     entityview: near living, mobs, projectiles:" + counts);
        check.check("entityview: near is the game's getEntitiesOfClass, its order, nothing cut (living 2, mobs 1, projectiles 1)",
                ok && counts.toString().equals(" 2 1 1"));
    }

    private void players(EntityView view) {
        var game = level.players();
        Body[] out = new Body[game.size() + 3];
        int n = view.players(out);
        boolean ok = n == game.size();
        for (int i = 0; i < Math.min(n, game.size()); i++) {
            ok &= out[i] == EntityBody.of(game.get(i));
            same("player " + i, game.get(i));
        }
        if (!game.isEmpty()) ok &= view.players(new Body[game.size() - 1]) == -game.size();
        check.check("entityview: players are level.players, including spectators, in order, nothing cut", ok);
    }

    private void livingOnly() {
        Body a = EntityBody.of(arrow), s = EntityBody.of(stand);
        check.check("entityview: on the arrow (not living) the living ones throw", throwsOn(a::climbing) && throwsOn(a::speed) && throwsOn(a::lying) && throwsOn(a::sleeping)
                && throwsOn(a::leftHanded) && throwsOn(a::fallFlying) && throwsOn(a::health) && throwsOn(a::maxHealth) && throwsOn(a::lastHurtBy) && throwsOn(a::lastHurtTime) && throwsOn(a::killCredit) && throwsOn(a::yBodyRot));
        check.check("entityview: on the stand (living, no mob) leftHanded throws", throwsOn(s::leftHanded));
    }

    private static boolean throwsOn(Supplier<?> s) {
        try {
            s.get();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private void removed(EntityView view) {
        Body held = EntityBody.of(stand);
        double x = stand.getX(), sy = stand.getY(), z = stand.getZ();
        int id = stand.getId();
        stand.discard();
        same("removed, its Body held: stand", stand);
        check.check("entityview: a removed one is gone by its number, its held Body removed and where it was",
                view.byId(id) == null && held.removed() && !held.alive() && held.x() == x && held.y() == sy && held.z() == z && held == EntityBody.of(stand));
    }

    private void dimension(EntityView view) {
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        if (nether == null) {
            check.out("     entityview: no nether here, the change of dimension not checked");
            return;
        }
        Body held = EntityBody.of(dummy);
        int id = dummy.getId();
        Entity there = dummy.teleport(new TeleportTransition(nether, new Vec3(X + 0.5, 64, Z + 0.5), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
        boolean ok = held.removed() && view.byId(id) == null && there != null && EntityBody.of(there) != held;
        check.out(String.format(Locale.ROOT, "     entityview: to the nether: went %s, held removed %s (%s), by number here %s, there %s",
                there == null ? "no" : there == dummy ? "the same object" : "another object", held.removed(), dummy.getRemovalReason(),
                view.byId(id) == null ? "none" : "still", there == null ? "-" : there.level().dimension().identifier()));
        same("gone to the nether, its Body held: dummy", dummy);
        if (there != null) {
            // by its number there as the game has it there now (it may join that level only later)
            Entity found = nether.getEntity(there.getId());
            ok &= new LevelEntities(nether).byId(there.getId()) == (found == null ? null : EntityBody.of(found));
            check.out("     entityview: in the nether by its number the game finds it " + (found == null ? "not yet" : found == there ? "(the same)" : "(another!)"));
            // AiWater.ashore where no map is built: the answer of none the stages' swimmers do not give
            if (there instanceof Mob m)
                check.check("water: no cell ashore where the tactical map has none", AiWater.ashore(TacticalMap.of(nether), m, Long.MIN_VALUE) == Long.MIN_VALUE);
            there.discard();
        }
        check.check("entityview: gone to another dimension, its held Body is the one left (removed), the one there another", ok);
    }

    // AiRole's role of each of NTM's guns in the registry (a fresh stack) by the port (AiRoleBase, NtmGuns.fireTraits)
    // against AiRole.byFire as it was before it, copied below: the same, the whole table in the result
    private void roles() {
        List<String> differ = new ArrayList<>();
        java.util.Map<AiRole, Integer> count = new java.util.EnumMap<>(AiRole.class);
        net.minecraft.world.item.ItemStack before = dummy.getMainHandItem();
        Body db = EntityBody.of(dummy);
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            if (!(item instanceof com.hbm.items.weapon.sedna.GunBaseNTItem gun)) continue;
            net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
            dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, stack);
            AiRole now = AiRoles.by(db, stack);
            AiRole was = oldBase(gun, stack) ? AiRole.BASE : AiGrenadier.shell(stack) != null ? AiRole.GRENADIER
                    : acup.gunfeel.GunScope.scoped(stack) ? AiRole.MARKSMAN : AiRole.RIFLE;
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
            count.merge(now, 1, Integer::sum);
            check.out("     roles: " + id + " " + was + (now == was ? "" : " -> " + now));
            if (now != was) differ.add(id + " " + was + " -> " + now);
        }
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, before);
        check.check("roles: each NTM gun's role by the port is AiRole.byFire's before it, " + count + (differ.isEmpty() ? "" : ": " + differ),
                differ.isEmpty() && count.getOrDefault(AiRole.BASE, 0) > 0);
    }

    private void owners() {
        var projectile = (net.minecraft.world.entity.projectile.Projectile) arrow;
        Body body = EntityBody.of(arrow);
        boolean same = EntityBody.of(dummy).owner() == null && EntityBody.of(stand).owner() == null;
        for (Entity owner : new Entity[] {null, dummy, stand, arrow, null}) {
            projectile.setOwner(owner);
            Body expected = owner == null ? null : EntityBody.of(owner);
            same &= body.owner() == expected && body.owner() == expected;
            if (expected != null) {
                same &= expected.living() == (owner instanceof net.minecraft.world.entity.LivingEntity);
                if (owner instanceof net.minecraft.world.entity.LivingEntity living)
                    same &= AiTeamsBase.own(EntityBody.of(dummy), expected) == AiTeams.own(dummy, living);
            }
        }
        check.check("entityview: projectile owner is live, nullable and canonical, including a nonliving owner", same);
    }

    // AiRole.byFire as it was before NtmGuns.fireTraits (2026-11-20), the stand's "before"
    @SuppressWarnings("rawtypes")
    private static boolean oldBase(com.hbm.items.weapon.sedna.GunBaseNTItem gun, net.minecraft.world.item.ItemStack stack) {
        try {
            com.hbm.items.weapon.sedna.Receiver rec = NtmApi.receivers(gun.getConfig(stack, 0), stack)[0];
            com.hbm.items.weapon.sedna.mags.Magazine mag = rec.getMagazine(stack);
            if (mag == null || !rec.getRefireOnHold(stack) || rec.getDelayAfterFire(stack) > 4) return false;
            if (!(mag.getType(stack, null) instanceof com.hbm.items.weapon.sedna.BulletConfig b) || b.velocity < 5F
                    || acup.gunfeel.BeamLasers.laser(b)) return false;
            int need = Math.max(1, Math.round(acup.gunfeel.ReaimTimes.number(AiRoleBase.MAG_KEY, 40)));
            return !(mag instanceof com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase) || mag.getCapacity(stack) >= need;
        } catch (RuntimeException e) {
            return false;
        }
    }

}
