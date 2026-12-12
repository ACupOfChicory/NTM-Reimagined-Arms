package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.gunfeel.ClientClasses;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// The node's mixin configs have no plugin to tell Compat which DE runs: the mod does, or every DE counts as tested.
class NodeVersionsTest {
    @AfterEach
    void back() {
        Compat.setVersions(null, "", true);
    }

    @Test
    void aDeOutsideTheRangeIsNotTested() {
        NodeVersions.set("1.0.0-beta.16", "[1.0.0-beta.16]");
        assertEquals("1.0.0-beta.16", Compat.hbmVersion());
        assertTrue(Compat.inRange());
        NodeVersions.set("1.0.0-beta.17", "[1.0.0-beta.16]");
        assertEquals("1.0.0-beta.17", Compat.hbmVersion());
        assertFalse(Compat.inRange());
    }

    @Test
    void theModSaysThemAsItIsMade() throws IOException {
        assertTrue(ClientClasses.calls("acup/gunfeel/GunFeelMod").contains("NodeVersions.read(Lnet/neoforged/fml/ModContainer;)V"));
    }
}
