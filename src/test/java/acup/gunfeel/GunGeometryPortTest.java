package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.hbm.render.loader.GroupObject;

/** core's GunGeometryBase steps through NTM's quads by its own STRIDE: NTM's. */
class GunGeometryPortTest {
    @Test
    void strideIsNtms() {
        assertEquals(GroupObject.STRIDE, GunGeometryBase.STRIDE);
    }
}
