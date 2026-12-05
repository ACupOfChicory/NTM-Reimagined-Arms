package acup.gunfeel.ai;

import java.util.List;
import org.jspecify.annotations.Nullable;

final class AiCommandBase {
    /** where the decision journal goes (DebugLog's file) */
    static final String JOURNAL = "logs/ntm-gunfeel-debug.log";

    /** what the colours of /armsai debug rooms mean, said as it is turned on */
    static final String[] LEGEND = {
            "Buildings as the AI reads them, radius %d (again: hide):",
            " floor in a colour: a room, each its own; over its middle its number, room or corridor, its cells",
            " orange cell with a frame: a way (a doorway, a hole, a corridor's mouth); red: with a door; bright blue: over a sill (a window they climb through); a post in it: it leads out from under the roof",
            " small yellow and pink blocks: the cells beside a way where a squad stacks up (pink: the first room's side, yellow: the other side or outside)",
            " light blue pane in a wall: a window seen and shot through and not walked through; paler: glazed",
            " white bars on a floor: stairs; white rungs: a ladder",
            " grey cross: under a roof, but no building (a cave, under a tree)",
            " /armsai debug walls: the blocks of the rooms' shells (brown: the ground, blue-grey: put there, green: someone lives there)",
            " /armsai debug dump: all of it in numbers, here and in " + JOURNAL};

    private AiCommandBase() {
    }

    static String debug(boolean on, int radius) {
        return on ? "AI cells shown, radius " + radius + "; AI decisions go to " + JOURNAL : "AI cells hidden";
    }

    static String rooms(boolean on, String line, int radius) {
        return on ? String.format(java.util.Locale.ROOT, line, radius) : "AI buildings hidden";
    }

    static String terrain(boolean on, int radius) {
        return !on ? "AI terrain hidden"
                : "The lie of the land as the AI reads it, radius " + radius + " (again: hide): squares of 4 x 4 blocks, red where one sees nowhere to green where one sees far; "
                        + "a white frame: a height, dark blue: a hollow, light blue: water; a green cross: under the crowns of trees; "
                        + "over each chunk how far one sees from it (blocks) and how high it stands over the land around";
    }

    static String walls(boolean on) {
        return on ? "AI buildings: the blocks of the rooms' shells shown (brown: the ground, blue-grey: put there, green: someone lives there)"
                : "AI buildings: the blocks of the rooms' shells hidden";
    }

    static String log(boolean on, boolean watching) {
        return on ? "AI decisions go to " + JOURNAL
                : "AI decision journal off" + (watching ? " (on while anyone watches /armsai debug)" : "");
    }

    static String spawn(int n, String kind, String team, String kitted, int count) {
        return n + " AI " + kind.toLowerCase(java.util.Locale.ROOT) + (n == 1 ? "" : "s")
                + " spawned" + (team == null ? "" : " in team " + team) + kitted + (n < count ? " (no room for " + (count - n) + ")" : "");
    }

    static String clear(int n) {
        return n + " AI mobs removed";
    }

    static String ammo(int n, int rounds, boolean infinite) {
        return n + " AI mobs now carry "
                + (infinite ? "endless rounds" : rounds + " rounds") + " besides their guns";
    }

    static String bunker(int n, boolean on) {
        return "A bunker " + AiBunkerBuild.BUNKER_AWAY + " blocks ahead, its slit facing you, one inside at it (team bunker_in); " + n
                + " AI dummies beside you behind a low wall with a grenade each (team bunker_out)" + (on ? "" : "; aiBunker is off: they take it as any building");
    }

    static String spawnKit(String kitted, int suppliers, int medics) {
        return kitted + (suppliers == 0 ? "" : ", " + suppliers + (suppliers == 1 ? " of them a supplier" : " of them suppliers"))
                + (medics == 0 ? "" : ", " + medics + (medics == 1 ? " of them a medic" : " of them medics"));
    }

    static String dumpFirst(List<String> lines) {
        return lines.get(0);
    }

    static String dumpMore(int lines) {
        return (lines - 1) + " more lines in " + JOURNAL;
    }

    static String noItem(String id) {
        return "no item " + id;
    }

    static String info(@Nullable String map, int n, String roles, String senses, String cover,
                       String marksman, String grenadier, String medic, String commander) {
        return (map == null ? "no tactical map in this level" : map) + "\nAI mobs "
                + n + " (" + roles + "); senses: " + senses + "; " + cover + "; " + marksman + "; " + grenadier + "; " + medic + "; " + commander;
    }

    static String infoTerrain(String text, @Nullable String terrain) {
        return terrain == null ? text : text + "\n" + terrain;
    }
}
