package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;

// A bullet's crumbs take the block's picture at its place, as 26.2's do: a block that shows another one (a cover, a
// frame) has it in its model data, which the state alone does not know.
class CrumbSpriteTest {
    @Test
    void theCrumbsAskForTheBlockAtItsPlace() throws IOException {
        assertTrue(ClientClasses.calls("acup/gunfeel/BulletFx").stream().anyMatch(c -> c.startsWith("BlockModelShaper.getTexture(")
                && c.contains("Level;") && c.contains("BlockPos;")), "the sprite by the level and the place");
    }
}
