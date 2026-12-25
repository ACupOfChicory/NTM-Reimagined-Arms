package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.*;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import acup.gunfeel.*;
import acup.gunfeel.host.*;
import com.hbm.explosion.vanillant.ComposableExplosion;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

class WaterBlast26Test {
    private static ClassNode node(Class<?> c) throws Exception {
        ClassNode n = new ClassNode();
        try(InputStream in=c.getResourceAsStream("/"+c.getName().replace('.','/')+".class")) {
            assertNotNull(in);new ClassReader(in).accept(n,0);
        }
        return n;
    }
    private static MethodNode method(Class<?> c, String name) throws Exception {
        return node(c).methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();
    }
    private static List<String> accesses(Class<?> c,String name) throws Exception {
        List<String> out=new ArrayList<>();
        for(AbstractInsnNode i:method(c,name).instructions) {
            if(i instanceof FieldInsnNode f)out.add(f.owner+"."+f.name+":"+f.desc);
            if(i instanceof MethodInsnNode m)out.add(m.owner+"."+m.name+m.desc);
        }
        return out;
    }
    @Test void typedSignaturesAndAllOriginalHooksStayDeclared() throws Exception {
        assertEquals(WaterBlastBase.class,WaterBlast.class.getSuperclass());
        Map<String,Class<?>[]> methods=new LinkedHashMap<>();
        methods.put("begin",new Class<?>[]{ComposableExplosion.class,Level.class,double.class,double.class,double.class});
        methods.put("end",new Class<?>[]{});
        methods.put("size",new Class<?>[]{float.class});
        methods.put("distance",new Class<?>[]{double.class,Entity.class});
        methods.put("knockback",new Class<?>[]{double.class,Entity.class});
        methods.put("damage",new Class<?>[]{float.class,double.class,Entity.class,WaterBlast.Damage.class});
        methods.put("announce",new Class<?>[]{ComposableExplosion.class});
        for(var e:methods.entrySet()) {
            WaterBlast.class.getDeclaredMethod(e.getKey(),e.getValue());
            MethodNode m=method(WaterBlast.class,e.getKey());
            assertTrue(m.invisibleAnnotations.stream().anyMatch(a->a.desc.equals("Lacup/gunfeel/host/Hook;")
                    && Arrays.equals(new String[]{"Lacup/gunfeel/host/HookPoint;","WATER_BLAST"},(String[])a.values.get(1))));
        }
        assertEquals(boolean.class,WaterBlast.class.getDeclaredMethod("inWater",Entity.class).getReturnType());
        assertEquals(WaterBlast.Place.class,WaterBlast.class.getDeclaredMethod("place",LiquidPath.Fluids.class,Vec3.class).getReturnType());
        assertEquals(WaterBlast.Place.class,WaterBlast.class.getDeclaredMethod("place",Level.class,Vec3.class).getReturnType());
        assertTrue(WaterBlast.Place.class.isRecord());
        assertEquals(Vec3.class,WaterBlast.Place.class.getDeclaredMethod("surface").getReturnType());
        assertEquals(WaterBlast.class,WaterBlast.class.getDeclaredField("watch").getDeclaringClass());
        assertEquals(.5F,WaterBlast.ABOVE);
        assertSame(WaterBlastBase.BULLET,WaterBlast.BULLET);
    }
    @Test void floorMatchesMthAtDoubleEdges() {
        for(double x:new double[]{-0.0,0,Double.MIN_VALUE,-Double.MIN_VALUE,-1,1,-.02,.02,-1.02,1.02,
                Math.nextDown(-1.0),Math.nextUp(-1.0),Math.nextDown(1.0),Math.nextUp(1.0),
                Integer.MIN_VALUE,Integer.MAX_VALUE,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NaN,
                -Double.MAX_VALUE,Double.MAX_VALUE})assertEquals(Mth.floor(x),GameMath.floor(x),"floor "+x);
    }
    @Test void readsKeepActualGameAccessAndWatchAndSizeCounts() throws Exception {
        Class<?> reads=WaterBlast.Reads.class;
        assertEquals(List.of("net/minecraft/world/level/Level.isClientSide()Z"),accesses(reads,"clientLevel"));
        assertEquals(List.of("net/minecraft/world/entity/Entity.isInWater()Z"),accesses(reads,"inWater"));
        var watch=accesses(reads,"watch");
        assertEquals(1,watch.stream().filter(x->x.equals("acup/gunfeel/water/WaterBlast.watch:Ljava/util/function/Consumer;")).count());
        assertEquals(1,watch.stream().filter(x->x.startsWith("java/util/function/Consumer.accept")).count());
        assertEquals(List.of("com/hbm/explosion/vanillant/ComposableExplosion.posX:D","com/hbm/explosion/vanillant/ComposableExplosion.posY:D",
                "com/hbm/explosion/vanillant/ComposableExplosion.posZ:D","net/minecraft/world/phys/Vec3.<init>(DDD)V"),accesses(reads,"origin"));
        assertEquals(List.of("com/hbm/entity/projectile/BulletBaseMK4Entity.config:Lcom/hbm/items/weapon/sedna/BulletConfig;",
                "acup/gunfeel/water/WaterClasses.incendiary(Lcom/hbm/items/weapon/sedna/BulletConfig;)Z"),accesses(reads,"incendiary"));
        var send=accesses(reads,"send");
        var sizes=new ArrayList<Integer>();
        for(int i=0;i<send.size();i++)if(send.get(i).equals("com/hbm/explosion/vanillant/ComposableExplosion.size:F"))sizes.add(i);
        assertEquals(2,sizes.size());
        int payload=-1,near=-1;
        for(int i=0;i<send.size();i++) {
            if(send.get(i).startsWith("acup/gunfeel/water/WaterBlastPayload.<init>"))payload=i;
            if(send.get(i).startsWith("net/neoforged/neoforge/network/PacketDistributor.sendToPlayersNear"))near=i;
        }
        assertTrue(sizes.get(0)<payload && payload<sizes.get(1) && sizes.get(1)<near);
        assertEquals(List.of("acup/gunfeel/water/WaterBlast.place(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;)Lacup/gunfeel/water/WaterBlast$Place;"),
                accesses(reads,"place").subList(0,1));
    }
    @Test void typedEntriesRunWithTemporaryTestRegistration() throws Exception {
        URL main=WaterBlast.class.getProtectionDomain().getCodeSource().getLocation();
        URL tests=getClass().getProtectionDomain().getCodeSource().getLocation();
        // A separate loader keeps the temporary root from changing any other test's CoreServices.
        try(URLClassLoader isolated=new URLClassLoader(new URL[]{main,tests},getClass().getClassLoader()) {
            @Override protected Class<?> loadClass(String name,boolean resolve) throws ClassNotFoundException {
                if(!name.startsWith("acup.gunfeel."))return super.loadClass(name,resolve);
                synchronized(getClassLoadingLock(name)) {
                    Class<?> c=findLoadedClass(name);
                    if(c==null)c=findClass(name);
                    if(resolve)resolveClass(c);return c;
                }
            }
        }) {
            Class<?> harness=Class.forName(Harness.class.getName(),true,isolated);
            harness.getMethod("run").invoke(null);
        }
    }
    @Test void wiringRegistersTheReads() {
        var wiring=assertInstanceOf(Wiring.class,CoreServices.root());
        assertTrue(wiring.port(WaterShots.class) instanceof WaterBlast.Reads);
    }
    public static final class Harness {
        public static void run() throws Exception {
            var wiring=new Wiring();
            var reads=(WaterBlast.Reads)wiring.port(WaterShots.class);
            CoreServices.install(wiring);
            assertSame(reads,CoreServices.load(WaterShots.class,WaterShots.MISSING));
            assertThrows(NullPointerException.class,()->WaterBlast.begin(null,null,0,0,0));
            WaterBlast.end(); WaterBlast.end();
            assertEquals(Float.floatToRawIntBits(-0F),Float.floatToRawIntBits(WaterBlast.size(-0F)));
            assertEquals(Double.doubleToRawLongBits(-0.0),Double.doubleToRawLongBits(WaterBlast.distance(-0.0,null)));
            assertEquals(Double.doubleToRawLongBits(-0.0),Double.doubleToRawLongBits(WaterBlast.knockback(-0.0,null)));
            int[] count={0};
            assertEquals(17F,WaterBlast.damage(1,2,null,(s,k)->{count[0]++;return 17F;}));
            assertEquals(1,count[0]);
            assertThrows(NullPointerException.class,()->WaterBlast.inWater((Entity)null));
            var e=new ComposableExplosion(null,-0.0,-1.02,3.5,7F,null);
            var at=(Vec3)reads.origin(e);
            assertEquals(Double.doubleToRawLongBits(-0.0),Double.doubleToRawLongBits(at.x));
            assertEquals(-1.02,at.y);assertEquals(3.5,at.z);
            assertEquals(new Vec3(1,2,3),reads.point(1,2,3));
            Consumer<ComposableExplosion> replacement=x->{throw new AssertionError("watch reread");};
            try {
                WaterBlast.watch=x->{assertSame(e,x);count[0]++;WaterBlast.watch=replacement;};
                WaterBlast.announce(e);
                assertEquals(2,count[0]);assertSame(replacement,WaterBlast.watch);
            } finally { WaterBlast.watch=null; }
            assertSame(WaterBlastBase.BULLET,WaterBlast.BULLET);
        }
    }
}
