package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ContourFacadeTest {
    private static void bits(double expected,double actual) {
        assertEquals(Double.doubleToRawLongBits(expected),Double.doubleToRawLongBits(actual));
    }
    private static double number(Random r) {
        return switch(r.nextInt(6)) {
            case 0 -> 0.0;
            case 1 -> -0.0;
            case 2 -> r.nextGaussian()*1e6;
            case 3 -> r.nextGaussian()*1e-100;
            default -> r.nextGaussian()*3;
        };
    }
    @Test void pointKeepsTheGameVectorsOldExpression() {
        var random=new Random(0x4837262);
        int nonzero=0;
        for(int set=0;set<2400;set++) {
            var b=new ModelBox("point",number(random),number(random),number(random),
                    number(random),number(random),number(random),number(random),number(random),number(random),
                    number(random),number(random),number(random));
            double x=number(random),y=number(random),z=number(random);
            Vec3 expected=new Vec3(b.x()+x*b.ux()+y*b.vx()+z*b.wx(),b.y()+x*b.uy()+y*b.vy()+z*b.wy(),b.z()+x*b.uz()+y*b.vz()+z*b.wz());
            for(int repeat=0;repeat<2;repeat++) {
                Vec3 actual=Vecs.point(b,x,y,z);
                bits(expected.x,actual.x);bits(expected.y,actual.y);bits(expected.z,actual.z);
                if(actual.lengthSqr()>0) nonzero++;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(nonzero>0);
    }
}
