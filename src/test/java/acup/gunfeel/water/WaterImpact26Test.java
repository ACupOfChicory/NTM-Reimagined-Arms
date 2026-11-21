package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;
import java.io.InputStream;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import acup.gunfeel.*;
import acup.gunfeel.host.*;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.*;

class WaterImpact26Test {
    static ClassNode node(byte[] bytes) {
        ClassNode n=new ClassNode();new ClassReader(bytes).accept(n,0);return n;
    }
    static ClassNode node(Class<?> type) throws Exception {
        try(InputStream in=type.getResourceAsStream("/"+type.getName().replace('.','/')+".class")) {
            assertNotNull(in);return node(in.readAllBytes());
        }
    }
    static MethodNode method(ClassNode n,String name) {
        return n.methods.stream().filter(m->m.name.equals(name)).findFirst().orElseThrow();
    }
    static List<String> accesses(MethodNode m) {
        List<String> out=new ArrayList<>();
        for(AbstractInsnNode i:m.instructions) {
            if(i instanceof MethodInsnNode x)out.add(x.owner+"."+x.name+x.desc);
            if(i instanceof FieldInsnNode x)out.add(x.owner+"."+x.name+":"+x.desc);
        }
        return out;
    }
    static String instructions(MethodNode m) {
        Map<LabelNode,Integer> labels=new IdentityHashMap<>();
        int count=0;
        for(AbstractInsnNode i:m.instructions) {
            if(i instanceof LabelNode l)labels.put(l,count);
            if(i.getOpcode()>=0)count++;
        }
        StringBuilder b=new StringBuilder(m.desc);
        for(AbstractInsnNode i:m.instructions) {
            if(i.getOpcode()<0)continue;
            b.append(';').append(i.getOpcode());
            if(i instanceof VarInsnNode x)b.append(':').append(x.var);
            if(i instanceof FieldInsnNode x)b.append(':').append(x.owner).append('.').append(x.name).append(x.desc);
            if(i instanceof MethodInsnNode x)b.append(':').append(x.owner).append('.').append(x.name).append(x.desc).append(':').append(x.itf);
            if(i instanceof TypeInsnNode x)b.append(':').append(x.desc);
            if(i instanceof LdcInsnNode x)b.append(':').append(x.cst);
            if(i instanceof IntInsnNode x)b.append(':').append(x.operand);
            if(i instanceof JumpInsnNode x)b.append(':').append(labels.get(x.label));
            if(i instanceof IincInsnNode x)b.append(':').append(x.var).append(':').append(x.incr);
        }
        return b.toString();
    }
    static String hash(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    // the impact's hit is any HitResult: an entity's hit, not only a block's (the stand crashed on PierceShots.location)
    @Test void locationReadsAnyHit() {
        var reads=new WaterBlast.Reads();
        var at=new Vec3(1,2,3);
        assertSame(at,reads.location(new EntityHitResult(null,at)));
        assertSame(at,reads.location(BlockHitResult.miss(at,net.minecraft.core.Direction.UP,net.minecraft.core.BlockPos.ZERO)));
    }

    @Test void fireAndWeakBlastInstructionsMatchTheCompiledHead() throws Exception {
        ClassNode now=node(WaterImpact.class);
        Path baseline=Path.of(".codex-tmp/WaterImpact.before.class");
        Map<String,String> expected=Map.of(
                "noFire","8ad25a37acf1871c55397b5541eda298db1b644ed7b0394d24eefef59dae8c87",
                "fireBlast","577b1e644a7ec80bdebcf20f19fa35edeeda5c019a14411bc14f79a481506174",
                "weakBlast","8e352ca17c71b649dfdd1ba6a72831dd2ea8a9e0df30eb9d4ada8c22d8973701");
        for(var e:expected.entrySet()) {
            String actual=instructions(method(now,e.getKey()));
            if(Files.exists(baseline)) {
                String before=instructions(method(node(Files.readAllBytes(baseline)),e.getKey()));
                assertEquals(before,actual,e.getKey());
                System.out.println("HEAD "+e.getKey()+" "+hash(before));
            }
            assertEquals(e.getValue(),hash(actual),e.getKey());
        }
    }
    @Test void typedMethodsHooksHitsAndTheSingleCountersStayCompatible() throws Exception {
        assertEquals(WaterImpactBase.class,WaterImpact.class.getSuperclass());
        assertTrue(java.lang.reflect.Modifier.isFinal(WaterImpact.class.getModifiers()));
        Map<String,Class<?>[]> methods=new LinkedHashMap<>();
        methods.put("impact",new Class<?>[]{EntityBulletBaseMK4.class,HitResult.class,Runnable.class});
        methods.put("lambda",new Class<?>[]{EntityBulletBaseMK4.class,HitResult.class});
        methods.put("touch",new Class<?>[]{EntityBulletBaseMK4.class,Vec3.class});
        for(var e:methods.entrySet()) {
            WaterImpact.class.getDeclaredMethod(e.getKey(),e.getValue());
            MethodNode m=method(node(WaterImpact.class),e.getKey());
            assertTrue(m.invisibleAnnotations.stream().anyMatch(a->a.desc.equals("Lacup/gunfeel/host/Hook;")
                    && Arrays.equals(new String[]{"Lacup/gunfeel/host/HookPoint;","WATER_IMPACT"},(String[])a.values.get(1))));
        }
        assertEquals(boolean.class,WaterImpact.class.getDeclaredMethod("wet",EntityBulletBaseMK4.class,HitResult.class).getReturnType());
        assertEquals(boolean.class,WaterImpact.class.getDeclaredMethod("wet",Entity.class,Vec3.class).getReturnType());
        assertEquals(boolean.class,WaterImpact.class.getDeclaredMethod("sameShot",EntityBulletBaseMK4.class,EntityBulletBaseMK4.class).getReturnType());
        assertEquals(boolean.class,WaterImpact.class.getDeclaredMethod("goesOff",EntityBulletBaseMK4.class).getReturnType());
        assertEquals(void.class,WaterImpact.Hits.class.getDeclaredMethod("gunfeel$impact",HitResult.class).getReturnType());
        for(String field:List.of("searches","sameShots","touches"))
            assertEquals(WaterImpactBase.class,WaterImpact.class.getField(field).getDeclaringClass());
        assertTrue(node(WaterImpact.class).methods.stream().noneMatch(m->m.name.equals("<clinit>")));
        assertTrue(node(WaterImpactBase.class).methods.stream().noneMatch(m->m.name.equals("<clinit>")));
    }
    @Test void predicateAndGeometryKeepTheOriginalEagerOrderAndAllocations() throws Exception {
        ClassNode n=node(WaterBlast.Reads.class);
        MethodNode predicate=n.methods.stream().filter(m->m.name.startsWith("lambda$candidates$")).findFirst().orElseThrow();
        List<String> p=accesses(predicate);
        assertEquals(List.of(
            "com/hbm/entity/projectile/EntityBulletBaseMK4.isAlive()Z",
            "com/hbm/entity/projectile/EntityBulletBaseMK4.config:Lcom/hbm/items/weapon/sedna/BulletConfig;",
            "acup/gunfeel/water/WaterBullet.met(Lnet/minecraft/world/entity/Entity;)Z"),p);
        List<Integer> ops=new ArrayList<>();
        for(AbstractInsnNode i:predicate.instructions)if(i.getOpcode()>=0)ops.add(i.getOpcode());
        assertEquals(List.of(Opcodes.ALOAD,Opcodes.ALOAD,Opcodes.IF_ACMPEQ),ops.subList(0,3));
        List<String> selection=accesses(method(n,"candidates"));
        assertEquals(1,selection.size());
        assertTrue(selection.getFirst().startsWith("net/minecraft/world/level/Level.getEntitiesOfClass"));
        List<String> geometry=accesses(method(n,"touchPoint"));
        assertEquals(List.of(
            "com/hbm/entity/projectile/EntityBulletBaseMK4.getBoundingBox()Lnet/minecraft/world/phys/AABB;",
            "net/minecraft/world/phys/AABB.inflate(D)Lnet/minecraft/world/phys/AABB;",
            "net/minecraft/world/phys/AABB.contains(Lnet/minecraft/world/phys/Vec3;)Z",
            "net/minecraft/world/phys/AABB.clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;",
            "net/minecraft/world/phys/AABB.contains(Lnet/minecraft/world/phys/Vec3;)Z",
            "java/util/Optional.orElse(Ljava/lang/Object;)Ljava/lang/Object;"),geometry);
        for(String name:List.of("impact","lambda","touch")) {
            long allocations=0;
            for(AbstractInsnNode i:method(node(WaterImpact.class),name).instructions)
                if(i.getOpcode()==Opcodes.NEW||i.getOpcode()==Opcodes.ANEWARRAY||i.getOpcode()==Opcodes.INVOKEDYNAMIC)allocations++;
            assertEquals(0,allocations,name);
        }
        // The public forwarding entry has no closure; the decision overload has the original two alternatives.
        long captures=0;
        for(MethodNode m:node(WaterImpactBase.class).methods)if(m.name.equals("lambda"))
            for(AbstractInsnNode i:m.instructions)if(i instanceof InvokeDynamicInsnNode)captures++;
        assertEquals(2,captures);
    }
    @Test void realReadsStayPinnedAndExposeTheOriginalOperations() throws Exception {
        WaterShots reads=CoreServices.root().port(WaterShots.class);
        assertInstanceOf(WaterBlast.Reads.class,reads);
        Vec3 from=new Vec3(-.0,Double.MIN_VALUE,-3),to=new Vec3(4,2,-.0);
        AABB expected=new AABB(from,to).inflate(1.0);
        assertEquals(expected,reads.touchArea(from,to));
        ClassNode n=node(WaterBlast.Reads.class);
        assertEquals(List.of("com/hbm/entity/projectile/EntityBulletBaseMK4.position()Lnet/minecraft/world/phys/Vec3;"),accesses(method(n,"position")));
        // discard is the bullet's own operation since the clean-up: NtmBullets (DamageCap.Reads), the same call
        Class<?> bullets=CoreServices.root().port(acup.gunfeel.host.NtmBullets.class).getClass();
        assertEquals("acup.gunfeel.DamageCap$Reads",bullets.getName());
        assertEquals(List.of("com/hbm/entity/projectile/EntityBulletBaseMK4.discard()V"),accesses(method(node(bullets),"discard")));
        assertEquals(List.of("acup/gunfeel/water/WaterImpact.weakBlast(Lcom/hbm/entity/projectile/EntityBulletBaseMK4;Lnet/minecraft/world/phys/HitResult;)V"),accesses(method(n,"weakBlast")));
        assertEquals(List.of("acup/gunfeel/water/WaterTick.surfaceHit(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/HitResult;)Z"),accesses(method(n,"surfaceHit")));
        for(String name:List.of("logWeak","logDoused","logTouch")) {
            List<String> a=accesses(method(n,name));
            assertTrue(a.getFirst().endsWith(".getId()I"));
            assertTrue(a.getLast().startsWith("acup/gunfeel/TestLog.s"));
            List<String> strings=new ArrayList<>();
            for(AbstractInsnNode i:method(n,name).instructions)
                if(i instanceof LdcInsnNode x && x.cst instanceof String s)strings.add(s);
            assertEquals(name.equals("logTouch")?List.of("water","touch","other","at","mine","theirs"):
                    List.of("water",name.equals("logWeak")?"weak":"doused","at"),strings);
        }
    }
}
