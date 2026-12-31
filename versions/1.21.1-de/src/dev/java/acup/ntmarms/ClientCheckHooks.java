package acup.ntmarms;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.world.phys.Vec3;

/**
 * 1.21.1's checks as the game meets them: what its stands need of ClientChecks, the rest as in the jar. The shared one
 * names every stand of 26.2, most of which this node does not build.
 */
final class ClientCheckHooks implements ClientChecks {
    @Override public void gl54Drawn(PoseStack pose, Object mesh, String[] names) { Gl54CaseStand.drawn(pose); }
    @Override public void gl54Case(Vec3 at) { Gl54CaseStand.put(at); }
    @Override public void flashDrawn(PoseStack pose) { Gl54CaseStand.flash(pose); }
}
