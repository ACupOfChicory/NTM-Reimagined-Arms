package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class KitSameTest {
    private record Item(String path) {
        String getPath() { return path; }
    }

    private static final class Items {
        static final Item AIR = new Item("air");
    }

    private static final class BuiltInRegistries {
        static final BuiltInRegistries ITEM = new BuiltInRegistries();
        Item getKey(Item item) { return item; }
    }

    private static final class Mob {
        final AiBot bot;
        Mob(int reason) { bot = reason == 3 ? null : new AiBot(reason == 0 ? null : reason == 1 ? "no rounds" : "wrong round", this); }
        Mob(String reason) { bot = new AiBot(reason, this); }
        String getMainHandItem() { return bot.reason; }
    }

    private record AiBot(String reason, Mob mob) {
    }

    private static final class AiBots {
        static AiBot get(Mob mob) { return mob.bot; }
    }

    private static final class AiRoles {
        static void assign(AiBot bot, AiRole role) { }
    }

    private static void dress(Mob mob, Item[] armor) { }
    private static String load(AiBot bot, String ammo) { return bot.reason; }

    private record OldKit(Item[] armor, String ammo, String role) {
        /** puts it on the mobs; what was done, for the command's answer (", wearing …, loading …") */
        String putOn(List<Mob> mobs) {
            StringBuilder told = new StringBuilder();
            if (armor != null) {
                for (Mob m : mobs) dress(m, armor);
                List<String> pieces = new ArrayList<>();
                boolean bare = true;
                for (int i = 0; i < 4; i++) {
                    if (armor[i] == null) continue;
                    bare &= armor[i] == Items.AIR;
                    pieces.add(armor[i] == Items.AIR ? "no " + AiKit.SLOTS[i] + " piece" : BuiltInRegistries.ITEM.getKey(armor[i]).getPath());
                }
                told.append(bare && pieces.size() == 4 ? ", no armour" : ", wearing " + String.join(", ", pieces));
            }
            if (ammo != null) {
                int loaded = 0;
                Map<String, Integer> not = new LinkedHashMap<>();
                for (Mob m : mobs) {
                    AiBot bot = AiBots.get(m);
                    String why = bot == null ? "is no AI mob" : load(bot, ammo);
                    if (why == null) loaded++;
                    else not.merge(why, 1, Integer::sum);
                }
                if (loaded > 0) told.append(", ").append(loaded == mobs.size() ? "" : loaded + " ").append("loading ").append(ammo);
                not.forEach((why, n) -> told.append("; ").append(n).append(" keep").append(n == 1 ? "s its" : " their").append(" rounds: ").append(why));
            }
            if (role != null) {
                AiRole given = AiRole.named(role);
                for (Mob m : mobs) {
                    AiBot bot = AiBots.get(m);
                    if (bot != null) AiRoles.assign(bot, given);
                }
                told.append(given == null ? ", their roles by their guns" : ", role " + given.word());
            }
            return told.toString();
        }
    }

    @Test
    void putOnTextsMatchForEverySlotRoleAndLoadOutcome() {
        for (int shape = -1; shape < 81; shape++) {
            Item[] armor = shape < 0 ? null : new Item[4];
            int code = shape;
            if (armor != null) for (int i = 0; i < 4; i++, code /= 3)
                armor[i] = code % 3 == 0 ? null : code % 3 == 1 ? Items.AIR : new Item("piece_" + i);
            for (int count = 0; count <= 3; count++) for (int pattern = 0; pattern < 1 << (2 * count); pattern++) {
                List<Mob> mobs = new ArrayList<>();
                int bits = pattern;
                for (int i = 0; i < count; i++, bits >>= 2) mobs.add(new Mob(bits & 3));
                for (String ammo : Arrays.asList(null, "r556_ap", "hbm:ammo_standard_x"))
                    for (String role : roles()) {
                        String expected = new OldKit(armor, ammo, role).putOn(mobs);
                        StringBuilder actual = new StringBuilder();
                        if (armor != null) {
                            String[] names = new String[4];
                            for (int i = 0; i < 4; i++)
                                names[i] = armor[i] == null ? null : armor[i] == Items.AIR ? "" : armor[i].getPath();
                            actual.append(AiKitBase.armorTold(names));
                        }
                        if (ammo != null) {
                            List<String> reasons = new ArrayList<>();
                            for (Mob m : mobs) reasons.add(m.bot == null ? "is no AI mob" : m.bot.reason);
                            actual.append(AiKitBase.ammoTold(ammo, reasons));
                        }
                        if (role != null) actual.append(AiKitBase.roleTold(AiRole.named(role)));
                        assertEquals(expected, actual.toString());
                    }
            }
        }
    }

    private static List<String> roles() {
        List<String> words = new ArrayList<>(AiRole.words());
        words.add(null);
        return words;
    }

    private static String cannotLoad(String reason, String ammo) { return reason; }

    private static final class Bad extends RuntimeException {
        Bad(String message) { super(message); }
    }

    private static Bad bad(String message) { return new Bad(message); }

    private static void oldCheck(OldKit kit, List<AiBot> bots) {
        // a round none of them takes is a mistake, told before anything is changed
        if (kit.ammo != null) {
            boolean any = false;
            String why = null;
            for (AiBot b : bots) {
                String w = cannotLoad(b.mob.getMainHandItem(), kit.ammo);
                any |= w == null;
                if (why == null) why = w;
            }
            if (!any) throw bad(why);
        }
    }

    private static String oldNoneLoads(List<String> hands, String ammo) {
        List<AiBot> bots = new ArrayList<>();
        for (String hand : hands) bots.add(new Mob(hand).bot);
        try {
            oldCheck(new OldKit(null, ammo, null), bots);
            return null;
        } catch (Bad e) {
            return e.getMessage();
        }
    }

    @Test
    void refusalsMatchIncludingRepeatedAndMixedReasons() {
        String[] options = {null, "no NTM gun", "wrong round", "no rounds"};
        for (int count = 0; count <= 6; count++) for (int pattern = 0; pattern < 1 << (2 * count); pattern++) {
            List<String> reasons = new ArrayList<>();
            int bits = pattern;
            for (int i = 0; i < count; i++, bits >>= 2) reasons.add(options[bits & 3]);
            assertEquals(oldNoneLoads(reasons, "r556"), AiKitBase.noneLoads(reasons));
        }
    }
}
