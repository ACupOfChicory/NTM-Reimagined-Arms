package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;

// A mob Flywheel draws (a glyphid) never reaches the game's renderer, which draws F3+B on 1.21.1: the frame around it
// (MixinEntityMeshHits) must ask for its hitbox itself, and only for a mob Flywheel took.
class FlywheelHitboxTest {
    @Test
    void aMobFlywheelDrawsHasItsHitbox() throws IOException {
        Set<String> frame = ClientClasses.calls("acup/ntmarms/mixin/mc/MixinEntityMeshHits");
        assertTrue(frame.stream().anyMatch(c -> c.startsWith("ModelHitDebug.skipped(")), "nothing draws F3+B of a mob Flywheel took");
        Set<String> debug = ClientClasses.calls("acup/ntmarms/ModelHitDebug");
        assertTrue(debug.stream().anyMatch(c -> c.startsWith("VisualizationHelper.skipVanillaRender(")), debug.toString());
        assertTrue(debug.stream().anyMatch(c -> c.startsWith("EntityRenderDispatcherAccess.ntmarms$renderHitbox(")), debug.toString());
    }
}
