package acup.gunfeel.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ServerSettings;

class GuardSettingsTest {
    @AfterEach
    void done() {
        GuardSettings.fix(null);
        ServerSettings.useRemote(null);
    }

    private static GuardSettings with(Map<String, String> server) {
        ServerSettings.useRemote(new ServerSettings.Snapshot("", server, Map.of(), ""));
        return GuardSettings.get();
    }

    @Test
    void onUnlessTheServerSaysOff() {
        assertTrue(with(Map.of()).on());
        for (String word : new String[] { "off", "false", " Off ", "no", "0" }) assertFalse(with(Map.of("anticheat", word)).on(), word);
        for (String word : new String[] { "on", "true", "of", "", "watch" }) assertTrue(with(Map.of("anticheat", word)).on(), word);
    }

    /** ten centimetres past the head, and no key of the server's changes it or any other */
    @Test
    void theMarginsAreNoSetting() {
        assertEquals(0.1, GuardSettings.DEFAULTS.headMargin());
        assertEquals(GuardSettings.DEFAULTS, with(Map.of("headMargin", "8", "pathMargin", "8", "targetMargin", "8", "maxRewindMs", "2000")));
        assertEquals(GuardSettings.DEFAULTS.with(false), with(Map.of("anticheat", "off", "headMargin", "8")));
    }

    @Test
    void aStandsOwnCount() {
        var mine = new GuardSettings(true, 1, 2, 3, 4);
        GuardSettings.fix(mine);
        assertEquals(mine, with(Map.of("anticheat", "off")));
    }
}
