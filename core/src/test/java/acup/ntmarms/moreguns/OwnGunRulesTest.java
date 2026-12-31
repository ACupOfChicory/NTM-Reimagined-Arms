package acup.ntmarms.moreguns;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The rules of the mod's own three guns against the code of 26.2 and 1.21.1 they were taken from, which is kept here. */
class OwnGunRulesTest {
    private static final List<String> GUNS = List.of(GunMoves.MANDRAKE, GunMoves.SELF_CHARGER, GunMoves.NAUSEATOR);
    private static final List<String> ANIMATIONS = List.of("RELOAD", "RELOAD_CYCLE", "RELOAD_END", "CYCLE", "CYCLE_EMPTY", "CYCLE_DRY", "ALT_CYCLE", "SPINUP", "SPINDOWN", "EQUIP", "INSPECT", "JAMMED");

    // GunStrikes.orchestra as it was
    private static List<String> old(String gun, String type, int timer) {
        List<String> out = new ArrayList<>();
        boolean mandrake = gun.equals(GunMoves.MANDRAKE), lumps = gun.equals(GunMoves.NAUSEATOR);
        switch (type) {
            case "EQUIP" -> {
                if (timer == 6) out.add("LATCH 1.0 1.0");
            }
            case "CYCLE" -> {
                if (timer == 0 && mandrake) out.add("FLASH");
                if (timer == 1 && mandrake) out.add("CASE");
            }
            case "CYCLE_DRY" -> {
                if (timer == 0) out.add("DRY 1.0 1.0");
            }
            case "RELOAD" -> {
                if (mandrake) {
                    if (timer == GunMoves.DRUM_OUT) out.add("DRUM_OUT 1.0 0.85");
                    if (timer == GunMoves.DRUM_IN - 4) out.add("DRUM_IN 1.0 0.85");
                    if (timer == GunMoves.BOLT_BACK) out.add("BOLT 1.0 0.95");
                } else if (lumps && timer == GunMoves.BIOMASS_IN) out.add("BIOMASS 1.5 0.7");
            }
            case "JAMMED" -> {
                if (timer == 11 || timer == 18) out.add("CLEAR 1.0 0.9");
            }
            case "ALT_CYCLE" -> {
                if (timer == 3) out.add("SWING 0.6 " + (mandrake ? 0.8F : 1.2F));
                if (timer == (mandrake ? GunMoves.BUTT_HIT : GunMoves.STAB_HIT)) out.add("BLOW");
            }
            default -> {
            }
        }
        return out;
    }

    @Test
    void cuesAreAsTheyWere() {
        int seen = 0;
        for (String gun : GUNS) for (String type : ANIMATIONS) for (int t = 0; t < 120; t++) {
            OwnGunCues.Cue c = OwnGunCues.at(gun, type, t);
            List<String> now = c == null ? List.of() : List.of(c.sound() == null ? c.act().name() : c.sound() + " " + c.volume() + " " + c.pitch());
            assertEquals(old(gun, type, t), now, gun + " " + type + " " + t);
            seen += now.size();
        }
        // three draws, dry shots and pairs of a jam's clicks, the swings and blows; the drum, its shot, the lump
        assertEquals(3 + 3 + 6 + 6 + 3 + 2 + 1, seen);
        assertEquals(GunMoves.BUTT, OwnGunCues.blow(GunMoves.MANDRAKE));
        assertEquals(GunMoves.STAB, OwnGunCues.blow(GunMoves.SELF_CHARGER));
    }

    @Test
    void partsAreAsTheyWere() {
        Map<String, String> drawn = Map.of("mandrake_scope", "Scope", "mandrake_laser", "Laser", "mandrake_gravity", "Gravity", "mandrake_shocker", "Shocker",
                "selfcharger_scope", "Scope", "selfcharger_compressor", "Compressor");
        for (String gun : GUNS) for (String group : List.of("Gun", "Bolt", "Magazine", "Sight", "Scope", "Laser", "Gravity", "Shocker", "Compressor", "Reels", "Gear", "Ball")) {
            String was = null;
            for (String part : OwnGunParts.NAMES) if (part.startsWith(GunMoves.NAMES.get(gun)) && group.equals(drawn.get(part))) was = part;
            assertEquals(was, OwnGunParts.attachment(gun, group), gun + " " + group);
            for (int bits = 0; bits < 8; bits++) {
                boolean scoped = (bits & 1) != 0, loading = (bits & 2) != 0, on = (bits & 4) != 0;
                boolean shown = group.equals("Ball") ? loading : !(group.equals("Sight") && scoped) && on;
                assertEquals(shown, OwnGunParts.shown(group, scoped, loading, on), group + " " + bits);
            }
        }
        // saved in worlds
        int id = 74500;
        for (String part : List.of("mandrake_scope", "mandrake_laser", "mandrake_gravity", "mandrake_shocker", "selfcharger_scope", "selfcharger_compressor")) {
            assertEquals(id++, OwnGunParts.id(part));
            assertEquals(part.startsWith("mandrake") ? "gun_mandrake" : "gun_selfcharger", OwnGunParts.gun(part));
        }
        assertEquals("SCOPE", OwnGunParts.place("selfcharger_scope"));
        assertEquals("MANDRAKE_LASER", OwnGunParts.place("mandrake_laser"));
    }

    @Test
    void numbersAreAsTheyWere() {
        for (float up : new float[] {1.4F, 0.9F, 2.5F, 0.6F}) {
            assertEquals(0.55F * up, OwnGunNumbers.kick(up, true));
            assertEquals(up, OwnGunNumbers.kick(up, false));
        }
        assertEquals(12F, OwnGunNumbers.pressedWear(11F, 1F, 430F));
        assertEquals(430F, OwnGunNumbers.pressedWear(429.5F, 1F, 430F));
        assertTrue(OwnGunNumbers.leaves(true, 2));
        assertFalse(OwnGunNumbers.leaves(true, 3));
        assertFalse(OwnGunNumbers.leaves(false, 0));
        OwnGunHold h = OwnGunHold.of(GunMoves.MANDRAKE);
        assertEquals(-1.45F * 0.8F, h.x());
        assertEquals(-1.95F * 0.8F, h.y());
        assertEquals(1.45F * 0.8F, h.z());
        assertEquals(-1.12F, h.aimY(true));
        assertEquals(-1F, h.aimY(false));
        assertEquals(0.5F, h.aimZoom(true));
        assertEquals(0.25F, h.aimZoom(false));
        assertNull(OwnGunParts.attachment(GunMoves.NAUSEATOR, "Scope"));
    }
}
