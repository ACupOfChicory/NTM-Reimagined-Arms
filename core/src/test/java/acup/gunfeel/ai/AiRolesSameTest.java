package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.GameRandom;
import acup.gunfeel.host.Body;

class AiRolesSameTest {
    private static List<String> trace = new ArrayList<>();
    private static final Map<Body, ItemStack> HANDS = new IdentityHashMap<>();
    private static boolean supplyOn, medicOn;
    private static float supplyShare, medicShare;

    private static final class AiSupply {
        static boolean on() { trace.add("supply.on"); return supplyOn; }
        static float share() { trace.add("supply.share"); return supplyShare; }
    }
    private static final class AiMedic {
        static boolean on() { trace.add("medic.on"); return medicOn; }
        static float share() { trace.add("medic.share"); return medicShare; }
    }
    private static class Item {
        final String name;
        Item(String name) { this.name = name; }
        @Override public boolean equals(Object other) { return other instanceof Item item && name.equals(item.name); }
        @Override public int hashCode() { return name.hashCode(); }
    }
    private static final class ItemGunBaseNT extends Item {
        ItemGunBaseNT(String name) { super(name); }
    }
    private record ItemStack(Item item, boolean base, boolean shell, boolean scoped) {
        Item getItem() { trace.add("item"); return item; }
    }
    private static final class Data {
        String word;
        void remove(String key) { trace.add("remove:" + key); word = null; }
        void putString(String key, String word) { trace.add("put:" + key + ":" + word); this.word = word; }
        Optional<String> getString(String key) { trace.add("get:" + key); return Optional.ofNullable(word); }
    }
    private static final class Mob {
        AiBot bot;
        ItemStack stack;
        final Data data = new Data();
        Mob(ItemStack stack, boolean ai) {
            this.stack = stack;
            if (ai) bot = new AiBot(this);
        }
        ItemStack getMainHandItem() { trace.add("hand"); return stack; }
        Data getPersistentData() { trace.add("persistent"); return data; }
    }
    private static final class Gunner {
        final Body body = (Body) java.lang.reflect.Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class},
                (p, m, a) -> { throw new AssertionError(m.getName()); });
    }
    private static final class AiBot {
        final Mob mob;
        final Gunner gunner = new Gunner();
        AiRole assigned, role = AiRole.RIFLE;
        Item roleFor;
        AiBot(Mob mob) { this.mob = mob; HANDS.put(gunner.body, mob.stack); }
    }
    private static final class AiBots {
        static AiBot get(Mob mob) { trace.add("bot"); return mob.bot; }
    }
    private static final class AiRoleBase {
        static boolean base(Body body) { trace.add("base"); return HANDS.get(body).base; }
    }
    private static final class AiGrenadier {
        static Object shell(ItemStack stack) { trace.add("shell"); return stack.shell ? stack : null; }
    }
    private static final class PistolHold {
        static boolean scoped(ItemStack stack) { trace.add("scoped"); return stack.scoped; }
    }
    private static final class Tape implements GameRandom {
        final float[] values = {0F, 0.12499999F, 0.125F, 0.24999999F, 0.25F, 0.375F, 0.5F, 0.74999994F, 0.75F, 0.99999994F};
        int at;
        @Override public float nextFloat() { trace.add("float:" + at); return values[at++ % values.length]; }
        @Override public long nextLong() { throw new AssertionError(); }
        @Override public int nextInt(int bound) { throw new AssertionError(); }
        @Override public double nextDouble() { throw new AssertionError(); }
        @Override public boolean nextBoolean() { throw new AssertionError(); }
        @Override public double nextGaussian() { throw new AssertionError(); }
    }

    /**
 * A mob's role in the game (AiRole): by word, kept on the mob, dealt among mobs spawned by number, and worked out from
 * the gun in its hands.
 */
private static final class OldRoles {
    private OldRoles() {
    }

    /** a role by word for this mob, kept on it (null: by its gun again) */
    static void assign(AiBot bot, @org.jspecify.annotations.Nullable AiRole role) {
        bot.assigned = role;
        if (role == null) bot.mob.getPersistentData().remove(AiRole.ROLE_KEY);
        else bot.mob.getPersistentData().putString(AiRole.ROLE_KEY, role.word());
    }

    /** a role by word for this AI mob, from outside the package (the bench); nothing for a mob that is none or a word that is no role */
    public static void give(Mob mob, String word) {
        AiBot b = AiBots.get(mob);
        AiRole r = AiRole.named(word);
        if (b != null && r != null) assign(b, r);
    }

    /** the role kept on the mob, when it comes back into the world */
    static void restore(AiBot bot) {
        bot.assigned = bot.mob.getPersistentData().getString(AiRole.ROLE_KEY).map(AiRole::named).orElse(null);
    }

    /**
     * The roles dealt among mobs spawned by number with no role named (the owner, 2026-11-14): each is a supplier
     * with the share aiSupplyShare, else a medic with the share aiMedicShare, by chance, each on its own; no most to a
     * squad, there may be none or several. The rest go by their guns. How many were made {suppliers, medics}.
     */
    static int[] deal(java.util.List<? extends Mob> mobs, Tape rng) {
        int[] dealt = new int[2];
        if (!AiRole.on() || mobs.size() < AiRole.DEAL_FROM) return dealt;
        float supply = AiSupply.on() ? AiSupply.share() : 0F, medic = AiMedic.on() ? AiMedic.share() : 0F;
        for (Mob m : mobs) {
            AiBot b = AiBots.get(m);
            if (b == null || b.assigned != null) continue;
            float r = rng.nextFloat();
            if (r < supply) {
                assign(b, AiRole.SUPPLIER);
                dealt[0]++;
            } else if (r < supply + medic) {
                assign(b, AiRole.MEDIC);
                dealt[1]++;
            }
        }
        return dealt;
    }

    /** what it is to its squad: the role it was given by word, else the one its gun makes it */
    static AiRole of(AiBot bot) {
        if (!AiRole.on()) return AiRole.RIFLE;
        if (bot.assigned != null) return bot.assigned;
        ItemStack stack = bot.mob.getMainHandItem();
        if (stack.getItem() != bot.roleFor) {
            bot.roleFor = stack.getItem();
            bot.role = by(bot.gunner.body, stack);
        }
        return bot.role;
    }

    /** the role the gun in its main hand makes ({@code stack}, the one there) */
    static AiRole by(Body body, ItemStack stack) {
        if (!(stack.getItem() instanceof ItemGunBaseNT)) return AiRole.RIFLE;
        if (AiRoleBase.base(body)) return AiRole.BASE;
        if (AiGrenadier.shell(stack) != null) return AiRole.GRENADIER;
        return PistolHold.scoped(stack) ? AiRole.MARKSMAN : AiRole.RIFLE;
    }
}


    private static final acup.gunfeel.ai.AiRoleBase.Staff<AiBot> STAFF = new acup.gunfeel.ai.AiRoleBase.Staff<>() {
        @Override public AiBot bot(Object mob) { return AiBots.get((Mob) mob); }
        @Override public AiRole assigned(AiBot b) { return b.assigned; }
        @Override public void assigned(AiBot b, AiRole role) { b.assigned = role; }
        @Override public void stored(AiBot b, String word) {
            if (word == null) b.mob.getPersistentData().remove(AiRole.ROLE_KEY);
            else b.mob.getPersistentData().putString(AiRole.ROLE_KEY, word);
        }
        @Override public String stored(AiBot b) { return b.mob.getPersistentData().getString(AiRole.ROLE_KEY).orElse(null); }
        @Override public boolean supplyOn() { return AiSupply.on(); }
        @Override public float supplyShare() { return AiSupply.share(); }
        @Override public boolean medicOn() { return AiMedic.on(); }
        @Override public float medicShare() { return AiMedic.share(); }
        @Override public Object hand(AiBot b) { return b.mob.getMainHandItem(); }
        @Override public Body body(AiBot b) { return b.gunner.body; }
        @Override public boolean gunChanged(AiBot b, Object hand) {
            ItemStack stack = (ItemStack) hand;
            if (stack.getItem() != b.roleFor) {
                b.roleFor = stack.getItem();
                return true;
            }
            return false;
        }
        @Override public AiRole role(AiBot b) { return b.role; }
        @Override public void role(AiBot b, AiRole role) { b.role = role; }
        @Override public boolean isGun(Object hand) { return ((ItemStack) hand).getItem() instanceof ItemGunBaseNT; }
        @Override public boolean base(Body body) { return AiRoleBase.base(body); }
        @Override public boolean shell(Object hand) { return AiGrenadier.shell((ItemStack) hand) != null; }
        @Override public boolean scoped(Object hand) { return PistolHold.scoped((ItemStack) hand); }
    };

    @AfterEach
    void reset() {
        AiRole.on = true;
        HANDS.clear();
    }

    private static ItemStack stack(int flags) {
        return new ItemStack((flags & 1) != 0 ? new ItemGunBaseNT("gun") : new Item("stick"),
                (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0);
    }

    private static List<Mob> mobs(int count) {
        List<Mob> mobs = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Mob m = new Mob(stack(i & 15), i % 5 != 0);
            if (m.bot != null && i % 4 == 0) m.bot.assigned = AiRole.BASE;
            mobs.add(m);
        }
        return mobs;
    }

    @Test
    void dealMatchesTheRecordedDrawsAndSettingReads() {
        for (boolean on : new boolean[] {false, true}) for (int switches = 0; switches < 4; switches++)
            for (float supply : new float[] {0F, 0.125F, 0.5F, 1F})
                for (float medic : new float[] {0F, 0.25F, 0.5F, 1F}) for (int count : new int[] {0, 1, 2, 3, 31}) {
                    AiRole.on = on;
                    supplyOn = (switches & 1) != 0;
                    medicOn = (switches & 2) != 0;
                    supplyShare = supply;
                    medicShare = medic;
                    List<Mob> expected = mobs(count), actual = mobs(count);
                    Tape before = new Tape(), after = new Tape();
                    trace = new ArrayList<>();
                    int[] dealt = OldRoles.deal(expected, before);
                    List<String> calls = List.copyOf(trace);
                    trace = new ArrayList<>();
                    assertArrayEquals(dealt, acup.gunfeel.ai.AiRoleBase.deal(STAFF, actual, after));
                    assertEquals(calls, trace);
                    assertEquals(before.at, after.at);
                    for (int i = 0; i < count; i++) {
                        assertEquals(expected.get(i).data.word, actual.get(i).data.word);
                        if (expected.get(i).bot != null) assertSame(expected.get(i).bot.assigned, actual.get(i).bot.assigned);
                    }
                }
    }

    @Test
    void ofAndByMatchAllGunTraitsAssignedRolesAndCacheStates() {
        List<AiRole> assigned = new ArrayList<>(Arrays.asList(AiRole.values()));
        assigned.add(null);
        for (int flags = 0; flags < 16; flags++) {
            Mob m = new Mob(stack(flags), true);
            trace = new ArrayList<>();
            AiRole expectedBy = OldRoles.by(m.bot.gunner.body, m.stack);
            List<String> byCalls = List.copyOf(trace);
            trace = new ArrayList<>();
            assertSame(expectedBy, acup.gunfeel.ai.AiRoleBase.by(STAFF, m.bot.gunner.body, m.stack));
            assertEquals(byCalls, trace);
            for (boolean on : new boolean[] {false, true}) for (AiRole role : assigned)
                for (AiRole cached : AiRole.values()) for (int changed = 0; changed < 3; changed++) {
                    AiRole.on = on;
                    Mob expected = new Mob(stack(flags), true), actual = new Mob(stack(flags), true);
                    expected.bot.assigned = actual.bot.assigned = role;
                    expected.bot.role = actual.bot.role = cached;
                    // Equal names with distinct identities must still refresh the cache.
                    expected.bot.roleFor = changed == 0 ? expected.stack.item : changed == 1 ? null : new Item("gun");
                    actual.bot.roleFor = changed == 0 ? actual.stack.item : changed == 1 ? null : new Item("gun");
                    trace = new ArrayList<>();
                    AiRole answer = OldRoles.of(expected.bot);
                    List<String> calls = List.copyOf(trace);
                    trace = new ArrayList<>();
                    assertSame(answer, acup.gunfeel.ai.AiRoleBase.of(STAFF, actual.bot));
                    assertSame(expected.bot.role, actual.bot.role);
                    assertEquals(expected.bot.roleFor == expected.stack.item, actual.bot.roleFor == actual.stack.item);
                    assertEquals(calls, trace);
                }
        }
    }

    @Test
    void assignedWordsAndRestoreMatch() {
        List<String> words = new ArrayList<>(AiRole.words());
        words.addAll(Arrays.asList(null, "", "BASE", "unknown"));
        for (String word : words) {
            Mob expected = new Mob(stack(1), true), actual = new Mob(stack(1), true);
            expected.data.word = actual.data.word = word;
            trace = new ArrayList<>();
            OldRoles.restore(expected.bot);
            List<String> calls = List.copyOf(trace);
            trace = new ArrayList<>();
            acup.gunfeel.ai.AiRoleBase.restore(STAFF, actual.bot);
            assertSame(expected.bot.assigned, actual.bot.assigned);
            assertEquals(calls, trace);
            for (AiRole role : Arrays.asList(null, AiRole.BASE, AiRole.MEDIC)) {
                trace = new ArrayList<>();
                OldRoles.assign(expected.bot, role);
                calls = List.copyOf(trace);
                trace = new ArrayList<>();
                acup.gunfeel.ai.AiRoleBase.assign(STAFF, actual.bot, role);
                assertSame(expected.bot.assigned, actual.bot.assigned);
                assertEquals(expected.data.word, actual.data.word);
                assertEquals(calls, trace);
            }
        }
    }
}
