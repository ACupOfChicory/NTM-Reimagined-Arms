package acup.gunfeel.moreguns;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GunMovesTest {
    // a clip's end is its part's rest again: a turn that is no whole step of the part's shape is seen as a jump back
    @Test
    void everyTurnEndsWhereThePartLooksTheSame() {
        int turns = 0;
        for (String gun : GunMoves.NAMES.keySet()) for (String clip : new String[] {"EQUIP", "CYCLE", "CYCLE_DRY", "RELOAD", "JAMMED", "INSPECT", "ALT_CYCLE"}) {
            var tracks = GunMoves.clip(gun, clip);
            if (tracks == null) continue;
            for (var track : tracks) {
                double step = switch (track.part()) {
                    case "Gear" -> GunMoves.GEAR_STEP;
                    case "Reels" -> GunMoves.REELS_STEP;
                    default -> 0;
                };
                if (step == 0) continue;
                turns++;
                assertEquals(0, track.keys().getLast().rz() % step, 1e-6, gun + " " + clip + " " + track.part());
            }
        }
        assertEquals(7, turns);
    }
}
