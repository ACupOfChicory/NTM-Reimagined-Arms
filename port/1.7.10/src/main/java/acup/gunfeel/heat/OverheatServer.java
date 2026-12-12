package acup.gunfeel.heat;

import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;

/** STUB of the server part's OverheatServer (26.2: the heat's rules on the server): only where the muzzle is. */
public final class OverheatServer {
    private OverheatServer() {
    }

    public static Vec3 muzzle(EntityLivingBase e) {
        Body body = EntityBody.of(e);
        double[] look = new double[3], eye = new double[3];
        body.view(1F, look);
        body.eye(eye);
        return Vec3.createVectorHelper(Overheat.muzzleX(eye[0], look[0], look[2]), Overheat.muzzleY(eye[1], look[1], look[0], look[2]),
                Overheat.muzzleZ(eye[2], look[0], look[2]));
    }
}
