package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.junit.jupiter.api.Test;

// The armour on the first-person arm copies the pose ArmLayers gives the player model's arm, which must be the mod's own
// arm box's (5 pixels out, 2 down) for a slim skin too: 1.21.1's slim model rests its arms at 2.5 down.
class SlimArmArmorTest {
    @Test
    void theArmourSitsOnASlimArmAsOnAWideOne() {
        for (boolean slim : new boolean[]{false, true}) {
            ModelPart root = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot();
            for (boolean right : new boolean[]{true, false}) {
                ModelPart arm = root.getChild(right ? "right_arm" : "left_arm");
                arm.xRot = 1F;
                ArmLayers.rest(arm, right);
                String at = (slim ? "slim " : "wide ") + (right ? "right" : "left");
                assertEquals(right ? -5F : 5F, arm.x, at);
                assertEquals(2F, arm.y, at);
                assertEquals(0F, arm.z, at);
                assertEquals(0F, arm.xRot, at);
            }
        }
    }
}
