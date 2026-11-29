package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ArmRestSameTest {
    // bit for bit, any NaN as a NaN: its sign is the JIT's choice of operand order
    static void bits(float a, float b) {
        assertEquals(Float.floatToIntBits(a), Float.floatToIntBits(b));
    }

    static void vector(Vector3f a, Vector3f b) {
        bits(a.x, b.x); bits(a.y, b.y); bits(a.z, b.z);
    }

    static void matrix(Matrix4f a, Matrix4f b) {
        float[] x = a.get(new float[16]), y = b.get(new float[16]);
        for (int i = 0; i < 16; i++) bits(x[i], y[i]);
    }

    static Matrix4f pose(Random r, int n) {
        Matrix4f m = new Matrix4f().translation(r.nextFloat(), -r.nextFloat(), r.nextFloat())
                .rotateXYZ(r.nextFloat(), r.nextFloat(), r.nextFloat()).scale(.1F + r.nextFloat());
        if (n % 31 == 0) m.scale(0F);
        if (n % 47 == 0) m.m00(Float.NaN);
        return m;
    }

    @Test
    void wallAndMeasuredFrameSequences() {
        Random r = new Random(57021);
        WallMove wall = new WallMove();
        WallMoveOld old = new WallMoveOld();
        GunPlaceFrame<Object> frame = new GunPlaceFrame<>();
        GunPlaceFrameOld before = new GunPlaceFrameOld();
        WallMoveOld.GunAtWall.IN = .12F;
        WallMoveOld.GunAtWall.OUT = .19F;
        WallMoveOld.GunAtWall.LOWER = .07F;
        WallMoveOld.GunAtWall.MAX_PITCH = 86F;
        Object[] items = {new Object(), new Object()};
        long last = 0, now = 0;
        for (int n = 0; n < 1500; n++) {
            now += switch(n%17) {
                case 0 -> 200_000_001;
                case 1 -> 200_000_000;
                case 2 -> 199_999_999;
                case 3 -> 0;
                default -> 16_666_667;
            };
            wall.reset(now, last); old.reset(now, last);
            float dt = WalkSprintBase.dt(now, last);
            last = now;
            float to = n % 53 == 0 ? Float.NaN : r.nextFloat();
            float aiming = n%43==0?Float.NaN:r.nextFloat() * 2 - .5F;
            boolean firing = r.nextBoolean();
            wall.step(to, dt, firing, aiming, .12F, .19F, .07F);
            old.step(to, dt, firing, aiming);
            Object item = items[r.nextInt(2)];
            if (frame.measuredItem != item) { wall.rest(); old.wall = old.wallPitch = 0F; }
            float back = r.nextFloat();
            bits(back * (1F - Math.clamp(aiming, 0F, 1F)), wall.wallBack(back, aiming));
            float pitch = n % 61 == 0 ? Float.NaN : r.nextFloat() * 86;
            wall.pitch(pitch, 86F, dt, .12F, .19F); old.pitch(pitch, dt);
            bits(old.wall, wall.wall); bits(old.wallLow, wall.wallLow); bits(old.wallPitch, wall.wallPitch);
            Matrix4f base = pose(r, n), setup = pose(r, n + 3), applied = pose(r, n + 7);
            if (r.nextBoolean()) { frame.base(base); before.base(new GunPlaceFrameOld.Pose(base)); }
            frame.setup(setup); before.setup(new GunPlaceFrameOld.Pose(setup));
            if (r.nextBoolean()) { frame.applied(applied, item); before.applied(new GunPlaceFrameOld.Pose(applied), item); }
            matrix(before.moved(item), frame.moved(item));
            Measured a = new Measured(r, n), b = a.copy();
            frame.gunPlaced(item, a); before.gunPlaced(item, b);
            assertEquals(b.calls, a.calls);
            vector(before.PIVOT, frame.PIVOT); bits(before.length, frame.length);
            matrix(before.MOVED, frame.MOVED);
            assertSame(before.measuredItem, frame.measuredItem);
            assertEquals(before.haveApplied, frame.haveApplied);
            frame.gunPlaced(item, a); before.gunPlaced(item, b);
            assertEquals(b.calls, a.calls);
        }
    }

    static final class Measured implements GunPlaceFrame.Guns<Object>, PistolPlaces.Guns<Object> {
        Vector3f back, front, mid;
        Matrix4f moved = new Matrix4f();
        boolean ends, middle, animating, emptyCorners;
        final List<String> calls = new ArrayList<>();
        Measured(Random r, int n) {
            back = new Vector3f(r.nextFloat(), r.nextFloat(), r.nextFloat());
            front = new Vector3f(back).add(0, 0, r.nextFloat() + .1F);
            mid = new Vector3f(back).lerp(front, .5F);
            if (n % 29 == 0) mid.x = Float.NaN;
            if (n % 37 == 0) front.set(back);
            ends = n % 19 != 0; middle = n % 23 != 0;
            animating = n % 11 == 0; emptyCorners = n % 13 == 0;
            moved.rotateY(r.nextFloat()).translate(.01F, .03F, .02F);
        }
        Measured copy() {
            Measured m = new Measured(new Random(1), 1);
            m.back.set(back); m.front.set(front); m.mid.set(mid); m.moved.set(moved);
            m.ends=ends; m.middle=middle; m.animating=animating; m.emptyCorners=emptyCorners;
            return m;
        }
        public boolean ends(Object item, Vector3f b, Vector3f f) {
            calls.add("ends"); b.set(back); f.set(front); return ends;
        }
        public boolean middle(Object item, Vector3f m) { calls.add("middle"); m.set(mid); return middle; }
        public void placed(Object item, Vector3f b, Vector3f f, Vector3f d, Vector3f local, float len) {
            calls.add(raw(b) + raw(f) + raw(d) + raw(local) + Float.floatToIntBits(len));
        }
        public boolean animating() { calls.add("animating"); return animating; }
        public Vector3f[] corners(Object item) {
            calls.add("corners");
            return emptyCorners ? new Vector3f[0] : new Vector3f[] {new Vector3f(back).add(.1F,.1F,0), new Vector3f(front).sub(.1F,.1F,0)};
        }
        public Matrix4f moved(Object item) { calls.add("moved"); return moved; }
        static String raw(Vector3f v) {
            return List.of(Float.floatToIntBits(v.x), Float.floatToIntBits(v.y), Float.floatToIntBits(v.z)).toString();
        }
    }

    @SuppressWarnings("unchecked")
    static Map<Object, Vector3f[]> points(PistolPlaces<Object> p, String name) throws Exception {
        Field f = PistolPlaces.class.getDeclaredField(name); f.setAccessible(true);
        return (Map<Object, Vector3f[]>) f.get(p);
    }

    static void points(Map<Object, Vector3f[]> old, Map<Object, Vector3f[]> now) {
        assertEquals(old.keySet(), now.keySet());
        old.forEach((item, a) -> {
            Vector3f[] b = now.get(item); assertEquals(a.length, b.length);
            for (int i = 0; i < a.length; i++) vector(a[i], b[i]);
        });
    }

    @Test
    void pistolSetupPlacingFramedPlacedHipAndAim() throws Exception {
        Random r = new Random(47100);
        Measured a = new Measured(r, 1), b = a.copy();
        PistolPlaces<Object> now = new PistolPlaces<>(a);
        PistolPlacesOld old = new PistolPlacesOld(b);
        Object[] items = {new Object(), new Object()};
        for (int n = 0; n < 750; n++) {
            Measured sample = new Measured(r, n);
            a.back.set(sample.back); b.back.set(sample.back); a.front.set(sample.front); b.front.set(sample.front);
            a.mid.set(sample.mid); b.mid.set(sample.mid);
            a.ends=b.ends=sample.ends; a.middle=b.middle=sample.middle;
            a.animating=b.animating=sample.animating; a.emptyCorners=b.emptyCorners=sample.emptyCorners;
            Matrix4f view = pose(r, n + 2), pose = pose(r, n + 5);
            Object item = items[r.nextInt(2)];
            now.view(view); old.view(view); matrix(old.eye(), now.eye());
            now.setup(); old.setup();
            assertEquals(old.placing(), now.placing()); assertEquals(old.placing(), now.placing());
            now.framed(pose, item); old.framed(new GunPlaceFrameOld.Pose(pose), item);
            Object placed = n % 5 == 0 ? items[1] : item;
            now.placed(placed); old.placed(placed);
            points(old.ENDS, points(now,"ENDS")); points(old.CORNERS, points(now,"CORNERS"));
            Vector3f x = new Vector3f(1,2,3), y = new Vector3f(x);
            double ax=r.nextDouble(), ay=r.nextDouble(), az=n%41==0?Double.NaN:r.nextDouble();
            assertEquals(old.hip(new GunPlaceFrameOld.Pose(pose), item, ax, ay, az, x), now.hip(pose,item,ax,ay,az,y));
            vector(x,y);
            assertEquals(old.aim(new GunPlaceFrameOld.Pose(pose), item, ax, ay, az, x), now.aim(pose,item,ax,ay,az,y));
            vector(x,y); assertEquals(b.calls, a.calls);
            a.calls.clear(); b.calls.clear();
        }
    }

    @Test
    void armorAndProjectionEdgesAndRandomInputs() {
        Random r = new Random(11477);
        assertEquals(ArmorAbilitiesOld.TIER, ArmorAbilitiesBase.TIER);
        assertEquals(ArmorAbilitiesOld.BISMUTH, ArmorAbilitiesBase.BISMUTH);
        List<String> suits = new ArrayList<>(ArmorAbilitiesOld.TIER.keySet()); suits.add("UNKNOWN");
        String[] effects = {"speed","jump_boost","regeneration","strength","other"};
        String[] modes = {"all","off","tier8","unknown"};
        double[] edges = {Double.NaN,Double.NEGATIVE_INFINITY,-0.0,0,16,Double.POSITIVE_INFINITY};
        ArmorAbilitiesBase.Sight<ArmorAbilitiesOld.Viewer,ArmorAbilitiesOld.Entity> sight=new ArmorAbilitiesBase.Sight<>() {
            public boolean player(ArmorAbilitiesOld.Entity e) { return e instanceof ArmorAbilitiesOld.Player; }
            public double distance(ArmorAbilitiesOld.Viewer v,ArmorAbilitiesOld.Entity e) { return v.distanceTo(e); }
            public boolean sees(ArmorAbilitiesOld.Viewer v,ArmorAbilitiesOld.Entity e) { return v.hasLineOfSight(e); }
        };
        for (int n=0;n<2000;n++) {
            String suit=suits.get(r.nextInt(suits.size())), effect=effects[r.nextInt(effects.length)], mode=modes[r.nextInt(modes.length)];
            boolean mobility=r.nextBoolean(), bismuth=r.nextBoolean(), sees=r.nextBoolean();
            int strength=r.nextInt(7)-2, amp=r.nextInt(20)-3, tier=r.nextInt(12);
            var k=new ArmorAbilitiesBase.Keys(mobility,strength,bismuth);
            var ko=new ArmorAbilitiesOld.Keys(mobility,strength,bismuth);
            assertEquals(ArmorAbilitiesOld.amplifier(suit,effect,amp,ko),ArmorAbilitiesBase.amplifier(suit,effect,amp,k));
            assertEquals(ArmorAbilitiesOld.dashes(suit,amp,ko),ArmorAbilitiesBase.dashes(suit,amp,k));
            double dist=n%2==0?edges[n%edges.length]:r.nextDouble()*80, range=n%3==0?edges[(n+2)%edges.length]:r.nextDouble()*80;
            assertEquals(ArmorAbilitiesOld.thermalShows(mode,tier,dist,range,sees),ArmorAbilitiesBase.thermalShows(mode,tier,dist,range,sees));
            assertEquals(ArmorAbilitiesOld.vatsShows(mode),ArmorAbilitiesBase.vatsShows(mode));
            ArmorAbilitiesOld.Entity ent=r.nextBoolean()?new ArmorAbilitiesOld.Player():new ArmorAbilitiesOld.Entity();
            var vo=new ArmorAbilitiesOld.Viewer(dist,sees); var vn=new ArmorAbilitiesOld.Viewer(dist,sees);
            assertEquals(ArmorAbilitiesOld.thermalKeeps(mode,range,tier,vo,ent),ArmorAbilitiesBase.thermalKeeps(mode,range,tier,vn,ent,sight));
            assertEquals(vo.calls,vn.calls);
            boolean right=r.nextBoolean(), slim=r.nextBoolean();
            Matrix4f m=pose(r,n), view=pose(r,n+1);
            int crop=r.nextInt(13);
            float fov=r.nextFloat()*160, aspect=n%79==0?Float.NaN:r.nextFloat()*3;
            assertEquals(ArmScreenMathOld.onScreen(m,crop,right,slim,fov,aspect,view), ArmScreenMath.onScreen(m,crop,right,slim,fov,aspect,view));
            ArmBox box=ArmBox.cut(right,slim,crop);
            bits(slim?3F:4F,box.w()); bits(right?(slim?-2F:-3F):-1F,box.x0());
            bits(-2F+(12-crop),box.y0()); assertEquals(crop,box.n());
            assertEquals(right?40:32,box.au()); assertEquals(right?16:48,box.av());
            assertEquals(right?40:48,box.su()); assertEquals(right?32:48,box.sv());
            bits(right?-5F:5F,box.offsetX()); bits(2F,box.offsetY()); bits(0F,box.offsetZ());
            for (boolean sleeve : new boolean[] {false,true}) {
                ArmBox.Box part=sleeve?box.sleeve():box.arm();
                float[] expected=ArmBoxOld.cut(right,slim,crop,sleeve);
                float[] actual={part.x0(),part.y0(),part.z0(),part.w(),part.n(),part.depth(),part.u(),part.v(),part.capV(),part.grow(),
                        part.textureW(),part.textureH(),box.offsetX(),box.offsetY(),box.offsetZ()};
                for(int i=0;i<actual.length;i++) bits(expected[i],actual[i]);
            }
            Vector3f contact=new Vector3f(r.nextFloat(),r.nextFloat(),r.nextFloat());
            Vector3f[] trace=ArmBoxOld.trace(view,m,right,slim,crop,contact);
            Matrix4f inCamera=ArmScreenMath.inCamera(view,m);
            Vector3f grip=ArmScreenMath.grip(right,slim,contact), axis=ArmScreenMath.axis(right,slim);
            vector(trace[1],ArmScreenMath.wrist(inCamera,axis));
            vector(trace[2],ArmScreenMath.elbow(inCamera,axis,crop));
            vector(trace[0],inCamera.transformPosition(grip));
            assertEquals(ArmBoxOld.fmt(grip),ArmScreenMath.fmt(grip));
            assertEquals(ArmBoxOld.fmt(fov),ArmScreenMath.fmt(fov));
            String branch=n%2==0?"path part":"rest";
            assertEquals(ArmBoxOld.branchName(branch),ArmScreenMath.branchName(branch));
        }
    }

    @Test
    void aimSwapReadsTheGunOnlyOnANewPress() {
        AimSwap swap=new AimSwap();
        boolean[] down=new boolean[2], swapped=new boolean[2];
        Random r=new Random(511); int[] reads={0};
        for(int n=0;n<2000;n++) {
            int button=r.nextInt(2); boolean value=r.nextBoolean(), gun=r.nextBoolean();
            boolean read=value&&!down[button]; int was=reads[0];
            if(read) swapped[button]=gun;
            down[button]=value;
            boolean[] actual=swap.update(button,value,()->{ reads[0]++; return gun; });
            assertEquals(was+(read?1:0),reads[0]);
            assertArrayEquals(new boolean[]{down[0]&&!swapped[0]||down[1]&&swapped[1],down[1]&&!swapped[1]||down[0]&&swapped[0]},actual);
        }
    }
}
