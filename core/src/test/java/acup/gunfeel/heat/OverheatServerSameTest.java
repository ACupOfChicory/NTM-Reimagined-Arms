package acup.gunfeel.heat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ServerSettings;

// P10e: 26.2's OverheatServer before (Old) and after (Now, over core's OverheatTicks, worn, ownDelay and muzzle*) word
// for word, but for jam (the same text both sides), on stand-ins of NTM's gun (its values, state, receivers, the shot),
// the one holding it (its random, water, look) and the level (time, sounds, particles). Every read and write of the gun,
// every roll of the random, sound and particle goes to the log with its bits; after each call the result and the log
// the same, the two sides on two like worlds.
@SuppressWarnings({"unused", "all"})
class OverheatServerSameTest {
    // ---- the game's stand-ins

    static List<String> LOG = new ArrayList<>();

    static String b(double d) {
        return Long.toHexString(Double.doubleToRawLongBits(d));
    }

    static String b(float f) {
        return Integer.toHexString(Float.floatToRawIntBits(f));
    }

    static class Item {
    }

    static final class ItemStack {
        final int id;
        Item item;
        Overheat.Gun gun;
        final Map<String, Object> values = new TreeMap<>();
        final float[] wear = new float[2];
        ItemGunBaseNT.GunState state = ItemGunBaseNT.GunState.IDLE;
        boolean primary;
        int timer;

        ItemStack(int id) {
            this.id = id;
        }

        boolean isEmpty() {
            return false;
        }

        Item getItem() {
            LOG.add("item " + id);
            return item;
        }

        @Override
        public String toString() {
            return id + " " + values + " " + b(wear[0]) + " " + b(wear[1]) + " " + state + " " + primary + " " + timer;
        }
    }

    static final class Receiver {
        final String name;
        int delay = 2, jam = 10;
        float innate = 0.01F, volume = 1F, pitch = 1F;
        boolean canFire = true, sound = true;

        Receiver(String name) {
            this.name = name;
        }

        int getDelayAfterFire(ItemStack s) {
            LOG.add(name + ".delay " + s.id);
            return delay;
        }

        float getInnateSpread(ItemStack s) {
            LOG.add(name + ".innate " + s.id);
            return innate;
        }

        BiFunction<ItemStack, ItemGunBaseNT.LambdaContext, Boolean> getCanFire(ItemStack s) {
            LOG.add(name + ".canFire " + s.id);
            return (st, ctx) -> {
                LOG.add(name + ".canFire? " + st.id + " " + ctx);
                return canFire;
            };
        }

        BiConsumer<ItemStack, ItemGunBaseNT.LambdaContext> getOnFire(ItemStack s) {
            LOG.add(name + ".onFire " + s.id);
            return (st, ctx) -> LOG.add(name + ".fired " + st.id + " " + ctx);
        }

        Supplier<String> getFireSound(ItemStack s) {
            LOG.add(name + ".sound " + s.id);
            return sound ? () -> name + ".bang" : null;
        }

        float getFireVolume(ItemStack s) {
            LOG.add(name + ".volume " + s.id);
            return volume;
        }

        float getFirePitch(ItemStack s) {
            LOG.add(name + ".pitch " + s.id);
            return pitch;
        }
    }

    static final class GunConfig {
        Receiver[] receivers;

        Receiver[] getReceivers(ItemStack s) {
            LOG.add("receivers " + s.id + " " + (receivers == null ? "null" : receivers.length));
            return receivers;
        }
    }

    static final class ItemGunBaseNT extends Item {
        GunConfig config = new GunConfig();

        enum GunState {
            IDLE, COOLDOWN, JAMMED, DRAWING
        }

        GunConfig getConfig(ItemStack s, int i) {
            LOG.add("config " + s.id + " " + i);
            return config;
        }

        static final class LambdaContext {
            final GunConfig config;
            final LivingEntity entity;
            final Object inventory;
            final int index;

            LambdaContext(GunConfig config, LivingEntity entity, Object inventory, int index) {
                this.config = config;
                this.entity = entity;
                this.inventory = inventory;
                this.index = index;
            }

            GunConfig config() {
                LOG.add("ctx.config");
                return config;
            }

            LivingEntity entity() {
                LOG.add("ctx.entity");
                return entity;
            }

            @Override
            public String toString() {
                return "ctx(" + (entity == null ? "-" : entity.id) + " " + inventory + " " + index + ")";
            }
        }

        static int getValueInt(ItemStack s, String k) {
            Object v = s.values.get(k);
            LOG.add("int " + s.id + " " + k + " " + v);
            return v instanceof Integer i ? i : 0;
        }

        static void setValueInt(ItemStack s, String k, int v) {
            LOG.add("int= " + s.id + " " + k + " " + v);
            s.values.put(k, v);
        }

        static float getValueFloat(ItemStack s, String k) {
            Object v = s.values.get(k);
            LOG.add("float " + s.id + " " + k + " " + (v == null ? null : b((Float) v)));
            return v instanceof Float f ? f : 0F;
        }

        static void setValueFloat(ItemStack s, String k, float v) {
            LOG.add("float= " + s.id + " " + k + " " + b(v));
            s.values.put(k, v);
        }

        static float getWear(ItemStack s, int i) {
            LOG.add("wear " + s.id + " " + i);
            return s.wear[i];
        }

        static GunState getState(ItemStack s, int i) {
            LOG.add("state " + s.id + " " + i);
            return s.state;
        }

        static void setState(ItemStack s, int i, GunState v) {
            LOG.add("state= " + s.id + " " + i + " " + v);
            s.state = v;
        }

        static void setTimer(ItemStack s, int i, int t) {
            LOG.add("timer= " + s.id + " " + i + " " + t);
            s.timer = t;
        }

        static boolean getPrimary(ItemStack s, int i) {
            LOG.add("primary " + s.id + " " + i);
            return s.primary;
        }
    }

    // the game's Vec3 as 26.2 has it (normalize: none under 1e-5F, as probed on its Vec3; scale: multiply; add: each sum)
    static final class Vec3 {
        static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);
        final double x, y, z;

        Vec3(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Vec3 normalize() {
            double d0 = Math.sqrt(this.x * this.x + this.y * this.y + this.z * this.z);
            return d0 < 1.0E-5F ? ZERO : new Vec3(this.x / d0, this.y / d0, this.z / d0);
        }

        Vec3 add(Vec3 v) {
            return this.add(v.x, v.y, v.z);
        }

        Vec3 add(double x, double y, double z) {
            return new Vec3(this.x + x, this.y + y, this.z + z);
        }

        Vec3 scale(double f) {
            return new Vec3(this.x * f, this.y * f, this.z * f);
        }

        @Override
        public String toString() {
            return b(x) + " " + b(y) + " " + b(z);
        }
    }

    static final class RandomSource {
        final String name;
        final Random r;

        RandomSource(String name, long seed) {
            this.name = name;
            r = new Random(seed);
        }

        // a float set for the next draw (the test's: right at a chance's edge), else the random's
        Float force;

        float nextFloat() {
            float f = force != null ? force : r.nextFloat();
            force = null;
            LOG.add(name + ".nextFloat " + b(f));
            return f;
        }

        int nextInt(int bound) {
            int i = r.nextInt(bound);
            LOG.add(name + ".nextInt " + bound + " " + i);
            return i;
        }
    }

    static class Level {
        final int id;
        long time;

        Level(int id) {
            this.id = id;
        }

        boolean isClientSide() {
            LOG.add("client? " + id);
            return true;
        }

        long getGameTime() {
            LOG.add("time " + id);
            return time;
        }
    }

    static final class ServerLevel extends Level {
        ServerLevel(int id) {
            super(id);
        }

        @Override
        boolean isClientSide() {
            LOG.add("client? " + id);
            return false;
        }

        void playSound(Object player, double x, double y, double z, String sound, SoundSource source, float volume, float pitch) {
            LOG.add("sound " + id + " " + player + " " + b(x) + " " + b(y) + " " + b(z) + " " + sound + " " + source + " " + b(volume) + " " + b(pitch));
        }

        void sendParticles(String type, double x, double y, double z, int n, double dx, double dy, double dz, double speed) {
            LOG.add("particles " + id + " " + type + " " + b(x) + " " + b(y) + " " + b(z) + " " + n + " " + b(dx) + " " + b(dy) + " " + b(dz) + " " + b(speed));
        }
    }

    static class Entity {
        final int id;

        Entity(int id) {
            this.id = id;
        }
    }

    static class LivingEntity extends Entity {
        Level level;
        final RandomSource random;
        boolean wet;
        double lx, ly, lz, ex, ey, ez;

        LivingEntity(int id, Level level, long seed) {
            super(id);
            this.level = level;
            random = new RandomSource("random " + id, seed);
        }

        Level level() {
            LOG.add("level " + id);
            return level;
        }

        RandomSource getRandom() {
            LOG.add("random " + id);
            return random;
        }

        boolean isInWaterOrRain() {
            LOG.add("wet " + id);
            return wet;
        }

        int getId() {
            LOG.add("id " + id);
            return id;
        }

        Vec3 getViewVector(float t) {
            LOG.add("look " + id + " " + b(t));
            return new Vec3(lx, ly, lz);
        }

        Vec3 getEyePosition() {
            LOG.add("eyes " + id);
            return new Vec3(ex, ey, ez);
        }

        double getX() {
            LOG.add("x " + id);
            return ex;
        }

        double getY() {
            LOG.add("y " + id);
            return ey - 1.62;
        }

        double getZ() {
            LOG.add("z " + id);
            return ez;
        }
    }

    static final class Player extends LivingEntity {
        Player(int id, Level level, long seed) {
            super(id, level, seed);
        }

        Object getInventory() {
            LOG.add("inventory " + id);
            return "inv" + id;
        }
    }

    enum EquipmentSlot {
        MAINHAND, OFFHAND, CHEST
    }

    enum SoundSource {
        PLAYERS
    }

    static final class SoundEvents {
        static final String FIRE_EXTINGUISH = "fire_extinguish";
    }

    static final class ParticleTypes {
        static final String WHITE_SMOKE = "white_smoke";
    }

    static final class EntitySounds {
        static void play(LivingEntity e, double x, double y, double z, String sound, SoundSource source, float volume, float pitch) {
            LOG.add("entitySound " + e.id + " " + b(x) + " " + b(y) + " " + b(z) + " " + sound + " " + source + " " + b(volume) + " " + b(pitch));
        }
    }

    // 26.2's Overheat as it is (its gun looked up by the stand-in's own, on() a switch), on the stand-ins
    static final class Overheat extends OverheatBase {
        static boolean ON = true;

        static Gun gun(ItemStack stack) {
            LOG.add("gun " + (stack == null ? "null" : stack.id));
            if (stack == null || stack.isEmpty() || !(stack.item instanceof ItemGunBaseNT)) return null;
            return stack.gun;
        }

        static boolean on() {
            LOG.add("on");
            return ON;
        }

        static float heat(ItemStack stack, long now) {
            if (!on() || gun(stack) == null) return 0F;
            float h = ItemGunBaseNT.getValueFloat(stack, KEY_HEAT);
            if (h <= 0F) return 0F;
            return cooled(h, now - tick(stack, now), TAU);
        }

        static long tick(ItemStack stack, long now) {
            return unwrap(ItemGunBaseNT.getValueInt(stack, KEY_TICK), now);
        }

        static void set(ItemStack stack, float h, long now) {
            ItemGunBaseNT.setValueFloat(stack, KEY_HEAT, h < 1e-3F ? 0F : h);
            ItemGunBaseNT.setValueInt(stack, KEY_TICK, (int) (now & 0x7FFFFFFFL));
        }
    }

    // ---- the server's gunOverheat, as a server's sent settings

    static void scale(String v) {
        Map<String, String> m = new TreeMap<>();
        if (v != null) m.put("gunOverheat", v);
        ServerSettings.useRemote(new ServerSettings.Snapshot("", m, Map.of(), ""));
    }

    @AfterEach
    void plain() {
        ServerSettings.useRemote(null);
        Overheat.ON = true;
    }

    // ---- the classes

    static final class Old {
        private Old() {
        }

        /** a shot has been fired (server): its heat added, a stoppage maybe set for the next */
        public static void shot(ItemStack stack, ItemGunBaseNT.LambdaContext ctx) {
            LivingEntity shooter = ctx == null ? null : ctx.entity();
            if (shooter == null || ctx.config() == null || !(shooter.level() instanceof ServerLevel level) || !Overheat.on()) return;
            Overheat.Gun gun = Overheat.gun(stack);
            if (gun == null) return;
            float scale = Overheat.scale();
            if (scale <= 0F) return;
            long now = level.getGameTime();
            Receiver[] recs = ctx.config().getReceivers(stack);
            int delay = recs == null || recs.length == 0 ? gun.delay : recs[0].getDelayAfterFire(stack);
            float h = Overheat.afterShot(Overheat.heat(stack, now), gun, scale, delay);
            Overheat.set(stack, h, now);
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(now));
            if (shooter.getRandom().nextFloat() < Overheat.jamChance(gun, h)) ItemGunBaseNT.setValueInt(stack, Overheat.KEY_JAM, 1);
        }

        /** a shot's wear (NTM's: the gun's worn so far plus the round's) as the heat has it: the part the shot adds, times */
        public static float wear(ItemStack stack, int index, float wear, LivingEntity shooter) {
            if (shooter == null || shooter.level().isClientSide() || Overheat.gun(stack) == null) return wear;
            float before = ItemGunBaseNT.getWear(stack, index);
            float mult = Overheat.wearMult(Overheat.heat(stack, shooter.level().getGameTime()));
            if (mult <= 1F || wear <= before) return wear;
            return before + (wear - before) * mult;
        }

        /** the spread a shot gets on top of the rest from the heat */
        public static float spread(ItemStack stack, Receiver primary, LivingEntity shooter) {
            if (shooter == null || primary == null || Overheat.gun(stack) == null) return 0F;
            return Overheat.spreadAdd(Overheat.heat(stack, shooter.level().getGameTime()), primary.getInnateSpread(stack));
        }

        /** NTM ticks the gun (server; slot null: in an inventory, not worn) */
        public static void tick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
            if (!Overheat.on()) return;
            Overheat.Gun gun = Overheat.gun(stack);
            if (gun == null || !(entity instanceof LivingEntity living)) return;
            boolean held = slot == EquipmentSlot.MAINHAND;
            if (!held) {
                // out of the hand nothing waits: a stoppage or a cook-off set goes (a gun picked up later is not fired by an old one)
                if (ItemGunBaseNT.getValueInt(stack, Overheat.KEY_JAM) != 0) ItemGunBaseNT.setValueInt(stack, Overheat.KEY_JAM, 0);
                if (ItemGunBaseNT.getValueInt(stack, Overheat.KEY_COOK) != 0) ItemGunBaseNT.setValueInt(stack, Overheat.KEY_COOK, 0);
            }
            if (ItemGunBaseNT.getValueFloat(stack, Overheat.KEY_HEAT) <= 0F) return;
            long now = level.getGameTime();
            float h = Overheat.heat(stack, now);
            if (living.isInWaterOrRain() && Overheat.wetNow(now)) {
                // the faster cooling: the air's and the water's on top, 1/TAU_WET in all
                float wet = Overheat.wetCooled(h);
                if (held && Overheat.wetHisses(h)) {
                    Vec3 m = muzzle(living);
                    level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.wetHissVolume(h), 1.6F);
                    level.sendParticles(ParticleTypes.WHITE_SMOKE, m.x, m.y, m.z, Overheat.steamPuffs(h), 0.08, 0.04, 0.08, 0.01);
                }
                Overheat.set(stack, wet, now);
                h = wet;
            } else if (held && h > Overheat.HISS_FROM && Overheat.hissNow(now, living.getId())) {
                Vec3 m = muzzle(living);
                level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.hissVolume(h), 1.9F);
            }
            if (held && gun == Overheat.Gun.M2) cookOff(stack, level, living, h, now);
        }

        /**
         * The M2 fires from a closed bolt: let go with the barrel hot, the round in the chamber may go off on its own a
         * moment after. Each stop rolls once (the tick of the last shot marks it); a pull before it goes takes it.
         */
        private static void cookOff(ItemStack stack, ServerLevel level, LivingEntity living, float h, long now) {
            ItemGunBaseNT.GunState state = ItemGunBaseNT.getState(stack, 0);
            int cook = ItemGunBaseNT.getValueInt(stack, Overheat.KEY_COOK);
            boolean idle = state == ItemGunBaseNT.GunState.IDLE && !ItemGunBaseNT.getPrimary(stack, 0);
            if (!idle) {
                if (cook != 0) ItemGunBaseNT.setValueInt(stack, Overheat.KEY_COOK, 0);
                return;
            }
            long last = Overheat.unwrap(ItemGunBaseNT.getValueInt(stack, Overheat.KEY_SHOT), now);
            int lastLow = Overheat.low(last);
            if (cook == 0) {
                if (!Overheat.cookRolls(ItemGunBaseNT.getValueInt(stack, Overheat.KEY_ROLLED), lastLow, last, now)) return;
                ItemGunBaseNT.setValueInt(stack, Overheat.KEY_ROLLED, lastLow);
                if (living.getRandom().nextFloat() >= Overheat.cookChance(Overheat.Gun.M2, h)) return;
                int delay = Overheat.COOK_DELAY_MIN + living.getRandom().nextInt(Overheat.COOK_DELAY_MAX - Overheat.COOK_DELAY_MIN + 1);
                // 0 is none: the tick it goes, never 0
                ItemGunBaseNT.setValueInt(stack, Overheat.KEY_COOK, Overheat.cookAt(now, delay));
                return;
            }
            // not yet: its tick ahead of now (by under a quarter of the 31 bits; the bits wrap round)
            if (!Overheat.cookDue(cook, now)) return;
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_COOK, 0);
            if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return;
            GunConfig cfg = gun.getConfig(stack, 0);
            Receiver rec = cfg.getReceivers(stack)[0];
            Player player = living instanceof Player p ? p : null;
            ItemGunBaseNT.LambdaContext ctx = new ItemGunBaseNT.LambdaContext(cfg, living, player != null ? player.getInventory() : null, 0);
            if (!rec.getCanFire(stack).apply(stack, ctx)) return;
            rec.getOnFire(stack).accept(stack, ctx);
            if (rec.getFireSound(stack) != null) EntitySounds.play(living, living.getX(), living.getY(), living.getZ(), rec.getFireSound(stack).get(),
                    SoundSource.PLAYERS, rec.getFireVolume(stack), rec.getFirePitch(stack));
            ItemGunBaseNT.setState(stack, 0, ItemGunBaseNT.GunState.COOLDOWN);
            ItemGunBaseNT.setTimer(stack, 0, rec.getDelayAfterFire(stack));
            // this shot is its stop's own: no second roll for it
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_ROLLED, ItemGunBaseNT.getValueInt(stack, Overheat.KEY_SHOT));
        }

        /** the stands: the gun's last shot at this tick (a trigger just let go) */
        public static void lastShot(ItemStack stack, long tick) {
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(tick));
        }

        /** about where the muzzle is: along the look from the eyes, a little down and to the right */
        public static Vec3 muzzle(LivingEntity e) {
            Vec3 look = e.getViewVector(1F);
            Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
            return e.getEyePosition().add(look.scale(1.1)).add(right.scale(0.25)).add(0, -0.25, 0);
        }
    }

    static final class Now {
        private Now() {
        }

        /** a shot has been fired (server): its heat added, a stoppage maybe set for the next */
        public static void shot(ItemStack stack, ItemGunBaseNT.LambdaContext ctx) {
            LivingEntity shooter = ctx == null ? null : ctx.entity();
            if (shooter == null || ctx.config() == null || !(shooter.level() instanceof ServerLevel level) || !Overheat.on()) return;
            Overheat.Gun gun = Overheat.gun(stack);
            if (gun == null) return;
            float scale = Overheat.scale();
            if (scale <= 0F) return;
            long now = level.getGameTime();
            Receiver[] recs = ctx.config().getReceivers(stack);
            int delay = Overheat.ownDelay(recs) ? gun.delay : recs[0].getDelayAfterFire(stack);
            float h = Overheat.afterShot(Overheat.heat(stack, now), gun, scale, delay);
            Overheat.set(stack, h, now);
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(now));
            if (shooter.getRandom().nextFloat() < Overheat.jamChance(gun, h)) ItemGunBaseNT.setValueInt(stack, Overheat.KEY_JAM, 1);
        }

        /** a shot's wear (NTM's: the gun's worn so far plus the round's) as the heat has it: the part the shot adds, times */
        public static float wear(ItemStack stack, int index, float wear, LivingEntity shooter) {
            if (shooter == null || shooter.level().isClientSide() || Overheat.gun(stack) == null) return wear;
            float before = ItemGunBaseNT.getWear(stack, index);
            float mult = Overheat.wearMult(Overheat.heat(stack, shooter.level().getGameTime()));
            return Overheat.worn(before, wear, mult);
        }

        /** the spread a shot gets on top of the rest from the heat */
        public static float spread(ItemStack stack, Receiver primary, LivingEntity shooter) {
            if (shooter == null || primary == null || Overheat.gun(stack) == null) return 0F;
            return Overheat.spreadAdd(Overheat.heat(stack, shooter.level().getGameTime()), primary.getInnateSpread(stack));
        }

        // the ticks' decisions (core's): NTM's gun, the one holding it and its level through these
        private static final OverheatTicks<ItemStack, LivingEntity, ServerLevel> TICKS = new OverheatTicks<>() {
            @Override
            protected int value(ItemStack stack, String key) {
                return ItemGunBaseNT.getValueInt(stack, key);
            }

            @Override
            protected void value(ItemStack stack, String key, int v) {
                ItemGunBaseNT.setValueInt(stack, key, v);
            }

            @Override
            protected float stored(ItemStack stack) {
                return ItemGunBaseNT.getValueFloat(stack, Overheat.KEY_HEAT);
            }

            @Override
            protected float heat(ItemStack stack, long now) {
                return Overheat.heat(stack, now);
            }

            @Override
            protected void set(ItemStack stack, float h, long now) {
                Overheat.set(stack, h, now);
            }

            @Override
            protected long time(ServerLevel level) {
                return level.getGameTime();
            }

            @Override
            protected boolean wet(LivingEntity living) {
                return living.isInWaterOrRain();
            }

            @Override
            protected int id(LivingEntity living) {
                return living.getId();
            }

            @Override
            protected void steam(ServerLevel level, LivingEntity living, float h) {
                Vec3 m = muzzle(living);
                level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.wetHissVolume(h), 1.6F);
                level.sendParticles(ParticleTypes.WHITE_SMOKE, m.x, m.y, m.z, Overheat.steamPuffs(h), 0.08, 0.04, 0.08, 0.01);
            }

            @Override
            protected void hiss(ServerLevel level, LivingEntity living, float h) {
                Vec3 m = muzzle(living);
                level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.hissVolume(h), 1.9F);
            }

            @Override
            protected boolean idleState(ItemStack stack) {
                return ItemGunBaseNT.getState(stack, 0) == ItemGunBaseNT.GunState.IDLE;
            }

            @Override
            protected boolean primary(ItemStack stack) {
                return ItemGunBaseNT.getPrimary(stack, 0);
            }

            @Override
            protected float nextFloat(LivingEntity living) {
                return living.getRandom().nextFloat();
            }

            @Override
            protected int nextInt(LivingEntity living, int bound) {
                return living.getRandom().nextInt(bound);
            }

            @Override
            protected void fire(ItemStack stack, LivingEntity living) {
                cookFire(stack, living);
            }
        };

        /** NTM ticks the gun (server; slot null: in an inventory, not worn) */
        public static void tick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
            if (!Overheat.on()) return;
            Overheat.Gun gun = Overheat.gun(stack);
            if (gun == null || !(entity instanceof LivingEntity living)) return;
            TICKS.tick(stack, level, living, gun, slot == EquipmentSlot.MAINHAND);
        }

        /** the M2's round cooking off: fired as NTM's receiver fires it, its stop's own (no second roll for it) */
        private static void cookFire(ItemStack stack, LivingEntity living) {
            if (!(stack.getItem() instanceof ItemGunBaseNT gun)) return;
            GunConfig cfg = gun.getConfig(stack, 0);
            Receiver rec = cfg.getReceivers(stack)[0];
            Player player = living instanceof Player p ? p : null;
            ItemGunBaseNT.LambdaContext ctx = new ItemGunBaseNT.LambdaContext(cfg, living, player != null ? player.getInventory() : null, 0);
            if (!rec.getCanFire(stack).apply(stack, ctx)) return;
            rec.getOnFire(stack).accept(stack, ctx);
            if (rec.getFireSound(stack) != null) EntitySounds.play(living, living.getX(), living.getY(), living.getZ(), rec.getFireSound(stack).get(),
                    SoundSource.PLAYERS, rec.getFireVolume(stack), rec.getFirePitch(stack));
            ItemGunBaseNT.setState(stack, 0, ItemGunBaseNT.GunState.COOLDOWN);
            ItemGunBaseNT.setTimer(stack, 0, rec.getDelayAfterFire(stack));
            // this shot is its stop's own: no second roll for it
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_ROLLED, ItemGunBaseNT.getValueInt(stack, Overheat.KEY_SHOT));
        }

        /** the stands: the gun's last shot at this tick (a trigger just let go) */
        public static void lastShot(ItemStack stack, long tick) {
            ItemGunBaseNT.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(tick));
        }

        /** about where the muzzle is: along the look from the eyes, a little down and to the right */
        public static Vec3 muzzle(LivingEntity e) {
            Vec3 look = e.getViewVector(1F), eye = e.getEyePosition();
            return new Vec3(Overheat.muzzleX(eye.x, look.x, look.z), Overheat.muzzleY(eye.y, look.y, look.x, look.z), Overheat.muzzleZ(eye.z, look.x, look.z));
        }
    }

    // ---- the run

    interface Side {
        void shot(ItemStack stack, ItemGunBaseNT.LambdaContext ctx);

        float wear(ItemStack stack, int index, float wear, LivingEntity shooter);

        float spread(ItemStack stack, Receiver primary, LivingEntity shooter);

        void tick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot);

        void lastShot(ItemStack stack, long tick);

        Vec3 muzzle(LivingEntity e);
    }

    static final Side OLD = new Side() {
        public void shot(ItemStack s, ItemGunBaseNT.LambdaContext c) {
            Old.shot(s, c);
        }

        public float wear(ItemStack s, int i, float w, LivingEntity e) {
            return Old.wear(s, i, w, e);
        }

        public float spread(ItemStack s, Receiver p, LivingEntity e) {
            return Old.spread(s, p, e);
        }

        public void tick(ItemStack s, ServerLevel l, Entity e, EquipmentSlot slot) {
            Old.tick(s, l, e, slot);
        }

        public void lastShot(ItemStack s, long t) {
            Old.lastShot(s, t);
        }

        public Vec3 muzzle(LivingEntity e) {
            return Old.muzzle(e);
        }
    };

    static final Side NOW = new Side() {
        public void shot(ItemStack s, ItemGunBaseNT.LambdaContext c) {
            Now.shot(s, c);
        }

        public float wear(ItemStack s, int i, float w, LivingEntity e) {
            return Now.wear(s, i, w, e);
        }

        public float spread(ItemStack s, Receiver p, LivingEntity e) {
            return Now.spread(s, p, e);
        }

        public void tick(ItemStack s, ServerLevel l, Entity e, EquipmentSlot slot) {
            Now.tick(s, l, e, slot);
        }

        public void lastShot(ItemStack s, long t) {
            Now.lastShot(s, t);
        }

        public Vec3 muzzle(LivingEntity e) {
            return Now.muzzle(e);
        }
    };

    // a world of a server level and a client's, a player, a mob, one on the client, an entity not living, and the guns:
    // M2s and AM-180s with a receiver, with none and with null, and an item not a gun; the same on each side
    static final class World {
        final ServerLevel level = new ServerLevel(1);
        final Level client = new Level(2);
        final List<LivingEntity> living = new ArrayList<>();
        final Entity thing = new Entity(13);
        final List<ItemStack> stacks = new ArrayList<>();
        final Receiver rec = new Receiver("rec"), rec2 = new Receiver("rec2");

        World() {
            living.add(new Player(10, level, 101));
            living.add(new LivingEntity(11, level, 102));
            living.add(new LivingEntity(12, client, 103));
            Object[][] guns = {{Overheat.Gun.M2, 1}, {Overheat.Gun.M2, 1}, {Overheat.Gun.AM180, 1}, {Overheat.Gun.M2, 0}, {Overheat.Gun.AM180, -1}, {null, 1}, {Overheat.Gun.M2, 2}};
            for (int i = 0; i < guns.length; i++) {
                ItemStack s = new ItemStack(20 + i);
                ItemGunBaseNT g = new ItemGunBaseNT();
                int n = (Integer) guns[i][1];
                g.config.receivers = n < 0 ? null : n == 0 ? new Receiver[0] : n == 1 ? new Receiver[] {rec} : new Receiver[] {rec2, rec};
                s.item = g;
                s.gun = (Overheat.Gun) guns[i][0];
                stacks.add(s);
            }
            ItemStack plain = new ItemStack(30);
            plain.item = new Item();
            plain.gun = Overheat.Gun.M2;
            stacks.add(plain);
            level.time = client.time = 100000;
        }

        String state() {
            StringBuilder sb = new StringBuilder();
            for (ItemStack s : stacks) sb.append(s).append('\n');
            for (LivingEntity e : living) sb.append(e.id).append(' ').append(e.wet).append('\n');
            return sb.toString();
        }
    }

    interface Op {
        Object run(World w, Side side);
    }

    final Map<String, Integer> seen = new TreeMap<>();

    void count(String what) {
        seen.merge(what, 1, Integer::sum);
    }

    static final float[] HEATS = {0F, 1e-4F, 0.3F, 0.5F, 0.6F, 0.7F, 0.79F, 0.8F, 0.81F, 0.85F, 0.9F, 0.95F, 1F, 1.3F};
    static final String[] SCALES = {null, "1", "1", "1", "0", "2.5", "-1", "0.5"};
    static final long[] JUMPS = {0, 1, 1, 2, 3, 5, 6, 10, 40, 0x20000000L, 0x40000000L};
    static final double[][] LOOKS = {{0, 1, 0}, {0, -1, 0}, {1e-6, 0.99, 2e-6}, {7.07e-6, 0.9, 7.07e-6}, {7.08e-6, 0.9, 7.08e-6}, {(double) 1.0E-5F, 0.5, 0}, {0, 0.3, (double) 1.0E-5F}, {Math.nextDown((double) 1.0E-5F), 0.5, 0}, {-0.6, 0.0, 0.8}, {0.70710678, 0, -0.70710678}};

    @Test
    void ticksAndShotsAsBefore() {
        World wo = new World(), wn = new World();
        Random r = new Random(17);
        for (int step = 0; step < 100000; step++) {
            Op op = op(r, step);
            LOG = new ArrayList<>();
            Object a = run(op, wo, OLD);
            List<String> la = LOG;
            LOG = new ArrayList<>();
            Object b = run(op, wn, NOW);
            List<String> lb = LOG;
            assertEquals(la, lb, "step " + step);
            assertEquals(String.valueOf(a), String.valueOf(b), "step " + step);
            assertEquals(wo.state(), wn.state(), "step " + step);
            String all = String.join("\n", la);
            if (all.contains(".fired")) count("cooked off");
            if (all.contains("canFire? ") && !all.contains(".fired")) count("cook-off not fired");
            if (la.stream().anyMatch(s -> s.contains(".nextInt"))) count("cook-off set");
            if (la.stream().anyMatch(s -> s.startsWith("int= ") && s.contains(KEY_COOK_NAME + " 0"))) count("cook-off cleared");
            if (la.stream().anyMatch(s -> s.startsWith("particles"))) count("steam");
            if (la.stream().anyMatch(s -> s.startsWith("sound") && s.endsWith(Integer.toHexString(Float.floatToRawIntBits(1.9F))))) count("hiss");
            if (la.stream().anyMatch(s -> s.startsWith("int= ") && s.contains(KEY_JAM_NAME + " 1"))) count("jam set");
            if (la.stream().anyMatch(s -> s.startsWith("int= ") && s.contains(KEY_ROLLED_NAME))) count("rolled");
            if (a instanceof String t && t.startsWith("worn")) count(t.substring(0, t.lastIndexOf(' ')));
        }
        System.out.println("OverheatServerSameTest: " + seen);
        for (String k : new String[] {"cooked off", "cook-off not fired", "cook-off set", "cook-off cleared", "steam", "hiss", "jam set", "rolled", "worn more", "worn as it was"})
            assertTrue(seen.getOrDefault(k, 0) >= 20, k + " " + seen);
    }

    // a throw is a result too (an M2 with no receiver: NTM's array out of bounds, on both sides)
    static Object run(Op op, World w, Side side) {
        try {
            return op.run(w, side);
        } catch (RuntimeException e) {
            return "threw " + e.getClass().getSimpleName();
        }
    }

    // the wet tick's cooled heat is what the cook-off rolls on: an M2 held hot (0.9 to 1.0) and still, in water at a wet
    // tick, a shot just before, rolled each time (the random walk above meets this together too seldom)
    @Test
    void wetCookOffAsBefore() {
        Overheat.ON = true;
        World wo = new World(), wn = new World();
        Random r = new Random(29);
        int set = 0;
        for (int i = 0; i < 4000; i++) {
            float h = 0.9F + r.nextFloat() * 0.1F;
            long at = 100000L + i * 10L;
            Op op = (w, side) -> {
                w.level.time = at;
                ItemStack s = w.stacks.get(0);
                s.values.put(OverheatBase.KEY_HEAT, h);
                s.values.put(OverheatBase.KEY_TICK, (int) w.level.time);
                s.values.put(OverheatBase.KEY_COOK, 0);
                s.state = ItemGunBaseNT.GunState.IDLE;
                s.primary = false;
                w.living.get(0).wet = true;
                side.lastShot(s, w.level.time - 1);
                side.tick(s, w.level, w.living.get(0), EquipmentSlot.MAINHAND);
                return null;
            };
            LOG = new ArrayList<>();
            Object a = run(op, wo, OLD);
            List<String> la = LOG;
            LOG = new ArrayList<>();
            Object b = run(op, wn, NOW);
            assertEquals(la, LOG, "wet " + i);
            assertEquals(String.valueOf(a), String.valueOf(b), "wet " + i);
            assertEquals(wo.state(), wn.state(), "wet " + i);
            if (la.stream().anyMatch(x -> x.contains(".nextInt"))) set++;
        }
        System.out.println("OverheatServerSameTest wet: cook-off set " + set);
        assertTrue(set >= 200, "wet set " + set);
    }

    // bytes interpreted by call over the same run of steps on each side (shot, wear, spread, tick, lastShot, muzzle; the
    // stand-ins' logs alike on both): new nowhere more
    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("OverheatServerSameTest: bytes interpreted (shot, wear, spread, tick, lastShot, muzzle; steps left out): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        // the last number: the steps left out (ReaimTimes looked at its file in them), at most 1 % of the 20000 or the
        // count has too wide a hole
        assertTrue(Long.parseLong(old[old.length - 1]) <= 200, "steps left out " + old[old.length - 1]);
        for (int i = 0; i < old.length - 1; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "call " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        static final com.sun.management.ThreadMXBean BEAN = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

        public static void main(String[] args) throws Exception {
            run();
            String[] out = run();
            System.out.println(out[0]);
            System.out.println(out[1]);
        }

        static long at() {
            return BEAN.getThreadAllocatedBytes(Thread.currentThread().getId());
        }

        // ReaimTimes looks at its file once a second of the clock, whatever call it falls in: a step either side of
        // which it looked is left out of both sides' counts
        static final java.lang.reflect.Field POLL;

        static {
            try {
                POLL = acup.gunfeel.ReaimTimes.class.getDeclaredField("lastPoll");
                POLL.setAccessible(true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        // ReaimTimes keeps the numbers read since the settings last changed: whoever reads first after a change fills
        // it. Made stale before each side's step, both fill it alike
        static final java.lang.reflect.Field STAMP, NUMBERS_STAMP;

        static {
            try {
                STAMP = acup.gunfeel.ReaimTimes.class.getDeclaredField("stamp");
                NUMBERS_STAMP = acup.gunfeel.ReaimTimes.class.getDeclaredField("numbersStamp");
                STAMP.setAccessible(true);
                NUMBERS_STAMP.setAccessible(true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static void stale() {
            try {
                NUMBERS_STAMP.setLong(null, STAMP.getLong(null) - 1);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static long poll() {
            try {
                return POLL.getLong(null);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }

        static Side measured(Side base, long[] bytes) {
            return new Side() {
                public void shot(ItemStack s, ItemGunBaseNT.LambdaContext c) {
                    long b0 = at();
                    base.shot(s, c);
                    bytes[0] += at() - b0;
                }

                public float wear(ItemStack s, int i, float w, LivingEntity e) {
                    long b0 = at();
                    float f = base.wear(s, i, w, e);
                    bytes[1] += at() - b0;
                    return f;
                }

                public float spread(ItemStack s, Receiver p, LivingEntity e) {
                    long b0 = at();
                    float f = base.spread(s, p, e);
                    bytes[2] += at() - b0;
                    return f;
                }

                public void tick(ItemStack s, ServerLevel l, Entity e, EquipmentSlot slot) {
                    long b0 = at();
                    base.tick(s, l, e, slot);
                    bytes[3] += at() - b0;
                }

                public void lastShot(ItemStack s, long t) {
                    long b0 = at();
                    base.lastShot(s, t);
                    bytes[4] += at() - b0;
                }

                public Vec3 muzzle(LivingEntity e) {
                    long b0 = at();
                    Vec3 v = base.muzzle(e);
                    bytes[5] += at() - b0;
                    return v;
                }
            };
        }

        // the same steps on two worlds, old and new by turns, step by step
        static String[] run() {
            Overheat.ON = true;
            ServerSettings.useRemote(null);
            long[] old = new long[6], now = new long[6], so = new long[6], sn = new long[6];
            Side mo = measured(OLD, so), mn = measured(NOW, sn);
            World wo = new World(), wn = new World();
            Random r = new Random(17);
            OverheatServerSameTest t = new OverheatServerSameTest();
            int left = 0;
            for (int step = 0; step < 20000; step++) {
                Op op = t.op(r, step);
                java.util.Arrays.fill(so, 0);
                java.util.Arrays.fill(sn, 0);
                long p0 = poll();
                LOG = new ArrayList<>();
                stale();
                OverheatServerSameTest.run(op, wo, mo);
                LOG = new ArrayList<>();
                stale();
                OverheatServerSameTest.run(op, wn, mn);
                if (poll() != p0) {
                    left++;
                    continue;
                }
                for (int i = 0; i < 6; i++) {
                    old[i] += so[i];
                    now[i] += sn[i];
                }
            }
            ServerSettings.useRemote(null);
            return new String[] {line(old) + " " + left, line(now) + " " + left};
        }

        static String line(long[] bytes) {
            StringBuilder sb = new StringBuilder();
            for (long v : bytes) sb.append(sb.length() == 0 ? "" : " ").append(v);
            return sb.toString();
        }
    }

    static final String KEY_COOK_NAME = OverheatBase.KEY_COOK, KEY_JAM_NAME = OverheatBase.KEY_JAM, KEY_ROLLED_NAME = OverheatBase.KEY_ROLLED;

    // one step, its numbers drawn now (the same op runs on both worlds)
    Op op(Random r, int step) {
        int si = r.nextInt(r.nextInt(3) == 0 ? 8 : 3), ei = r.nextInt(r.nextInt(4) == 0 ? 3 : 2);
        int what = r.nextInt(100);
        if (what < 22) {
            // the gun ticked: mostly in the hand, of the player or the mob; now and then of a thing not living
            EquipmentSlot slot = r.nextInt(6) == 0 ? EquipmentSlot.values()[1 + r.nextInt(2)] : r.nextInt(12) == 0 ? null : EquipmentSlot.MAINHAND;
            boolean thing = r.nextInt(30) == 0;
            return (w, side) -> {
                side.tick(w.stacks.get(si), w.level, thing ? w.thing : w.living.get(ei), slot);
                return null;
            };
        }
        if (what < 34) {
            int kind = r.nextInt(12);
            return (w, side) -> {
                ItemStack s = w.stacks.get(si);
                LivingEntity e = w.living.get(ei);
                ItemGunBaseNT.LambdaContext c = kind == 0 ? null
                        : new ItemGunBaseNT.LambdaContext(kind == 1 ? null : ((ItemGunBaseNT) w.stacks.get(0).item).config, kind == 2 ? null : e, "inv", 0);
                if (kind > 2 && s.item instanceof ItemGunBaseNT g) c = new ItemGunBaseNT.LambdaContext(g.config, e, "inv", 0);
                side.shot(s, c);
                return null;
            };
        }
        if (what < 42) {
            int idx = r.nextInt(2);
            int bk = r.nextInt(5);
            float before = bk < 3 ? bk * 7.5F : bk == 3 ? r.nextFloat() * 0.1F : r.nextFloat() * 20F, add = r.nextInt(4) == 0 ? -1F : r.nextInt(3) == 0 ? 0F : r.nextFloat() * 3F;
            boolean none = r.nextInt(15) == 0;
            // a wear not made as before + add too (then before + (wear - before) is not always wear, at 1 times)
            float given = r.nextInt(4) == 0 ? r.nextFloat() * 40F : before + add;
            return (w, side) -> {
                ItemStack s = w.stacks.get(si);
                s.wear[idx] = before;
                float got = side.wear(s, idx, given, none ? null : w.living.get(ei));
                return "worn " + (got != given ? "more" : "as it was") + " " + b(got);
            };
        }
        if (what < 47) {
            boolean none = r.nextInt(10) == 0, noRec = r.nextInt(10) == 0;
            return (w, side) -> b(side.spread(w.stacks.get(si), noRec ? null : w.rec, none ? null : w.living.get(ei)));
        }
        if (what < 52) {
            long back = r.nextInt(8) - 1;
            return (w, side) -> {
                side.lastShot(w.stacks.get(si), w.level.time - back);
                return null;
            };
        }
        if (what < 56) {
            double[] l = LOOKS[r.nextInt(LOOKS.length)];
            boolean random = r.nextBoolean();
            double lx = random ? r.nextDouble() * 2 - 1 : l[0], ly = random ? r.nextDouble() * 2 - 1 : l[1], lz = random ? r.nextDouble() * 2 - 1 : l[2];
            double ex = r.nextDouble() * 2000 - 1000, ey = r.nextDouble() * 300 - 60, ez = r.nextDouble() * 2000 - 1000;
            return (w, side) -> {
                LivingEntity e = w.living.get(ei);
                e.lx = lx;
                e.ly = ly;
                e.lz = lz;
                e.ex = ex;
                e.ey = ey;
                e.ez = ez;
                return side.muzzle(e);
            };
        }
        // the world changed alike on both sides (nothing called, nothing logged)
        int k = r.nextInt(100);
        if (k < 30) {
            long dt = JUMPS[r.nextInt(r.nextInt(10) == 0 ? JUMPS.length : 8)];
            return (w, side) -> {
                w.level.time += dt;
                w.client.time += dt;
                return null;
            };
        }
        if (k < 50) {
            float h = HEATS[r.nextInt(HEATS.length)];
            long back = r.nextInt(4);
            return (w, side) -> {
                ItemStack s = w.stacks.get(si);
                s.values.put(OverheatBase.KEY_HEAT, h);
                s.values.put(OverheatBase.KEY_TICK, (int) ((w.level.time - back) & 0x7FFFFFFFL));
                return null;
            };
        }
        if (k < 62) {
            boolean v = r.nextInt(3) == 0;
            return (w, side) -> {
                w.living.get(ei).wet = v;
                return null;
            };
        }
        if (k < 74) {
            ItemGunBaseNT.GunState st = r.nextInt(3) == 0 ? ItemGunBaseNT.GunState.values()[r.nextInt(4)] : ItemGunBaseNT.GunState.IDLE;
            boolean p = r.nextInt(5) == 0;
            return (w, side) -> {
                ItemStack s = w.stacks.get(si);
                s.state = st;
                s.primary = p;
                return null;
            };
        }
        if (k < 80) {
            // a cook-off or a stoppage left set on the gun, or none
            String key = r.nextBoolean() ? OverheatBase.KEY_COOK : OverheatBase.KEY_JAM;
            int v = r.nextInt(3) == 0 ? 0 : 1 + r.nextInt(50);
            return (w, side) -> {
                ItemStack s = w.stacks.get(si);
                s.values.put(key, key.equals(OverheatBase.KEY_COOK) && v != 0 ? OverheatBase.low(w.level.time + v - 20) : v);
                return null;
            };
        }
        if (k < 86) {
            boolean fire = r.nextInt(4) != 0, sound = r.nextInt(4) != 0;
            int delay = r.nextInt(5);
            return (w, side) -> {
                w.rec.canFire = fire;
                w.rec.sound = sound;
                w.rec.delay = delay;
                return null;
            };
        }
        if (k < 92) {
            String v = SCALES[r.nextInt(SCALES.length)];
            return (w, side) -> {
                scale(v);
                return null;
            };
        }
        if (k < 93) {
            // the next draw right at the cook-off's chance edges: 0 (a gun not hot enough) and 0.5 (COOK_MAX, at 1 and over)
            float f = r.nextBoolean() ? 0F : 0.5F;
            return (w, side) -> {
                w.living.get(ei).random.force = f;
                return null;
            };
        }
        if (k < 95) {
            boolean on = r.nextInt(6) != 0;
            return (w, side) -> {
                Overheat.ON = on;
                return null;
            };
        }
        // a level of another world's: the entity's level is the client's for a while
        boolean client = r.nextInt(3) == 0;
        return (w, side) -> {
            LivingEntity e = w.living.get(ei);
            e.level = client ? w.client : w.level;
            return null;
        };
    }
}
