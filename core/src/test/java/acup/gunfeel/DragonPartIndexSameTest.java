package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * DragonPartIndex with 26.2's wing choice against DragonModelParts.belongs as it was (main c69f232): its body word for word but
 * for getSubEntities, the parts' distances to the box given as which wing is nearer.
 */
class DragonPartIndexSameTest {
    private static int old(String name, boolean firstWingNearer) {
        int index=2;
        if(name.startsWith("root/head")) index=0;
        else if(name.startsWith("root/neck")) index=1;
        else if(name.startsWith("root/tail")) {
            String number=name.substring(9).split("/",2)[0];
            try { index=3+Math.min(2,Integer.parseInt(number)/4); } catch(NumberFormatException ignored) {}
        } else if(name.contains("wing")) index=firstWingNearer?6:7;
        return index;
    }

    private static int now(String name, boolean firstWingNearer) {
        int index = DragonPartIndex.index(name);
        if (index == DragonPartIndex.WING) index = firstWingNearer ? 6 : 7;
        return index;
    }

    @Test
    void sameIndexForTheDragonsNamesAndOthers() {
        List<String> names = new ArrayList<>(List.of("root", "root/head", "root/head/jaw", "root/headpiece", "root/neck",
                "root/neck3", "root/neck/neck1", "root/body", "root/body/left_wing", "root/body/right_wing/right_wing_tip",
                "root/left_wing", "root/wing", "root/tail", "root/tail/", "root/tailx", "root/tail-1", "root/tail+4",
                "root/tail 4", "root/tail99999999999", "root/tail4/wing", "root/neckwing", "wing", "", "root/body/wing_tip/shell"));
        for (int i = 0; i < 16; i++) { names.add("root/tail" + i); names.add("root/tail" + i + "/tip"); names.add("root/tail" + i + "/wool"); }
        for (var name : names) for (boolean first : new boolean[]{true, false})
            assertEquals(old(name, first), now(name, first), name + " " + first);
        assertEquals(DragonPartIndex.WING, DragonPartIndex.index("root/body/left_wing"));
        assertEquals(5, DragonPartIndex.index("root/tail15"));
        assertEquals(2, DragonPartIndex.index("root/tailx"));
    }
}
