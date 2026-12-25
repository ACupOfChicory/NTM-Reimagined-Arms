package acup.gunfeel;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.*;
import com.hbm.explosion.vanillant.ComposableExplosion;
import com.hbm.explosion.vanillant.standard.WeaponExplosionEntityProcessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Real NTM impacts and health losses in the stand's world. */
final class ExplosiveSmoke {
    private static final boolean ENABLED=Boolean.getBoolean("ntmgunfeel.checkExplosives");
    // the split the stand checks; deliberately not the production rule's
    private static final float BLAST_SHARE=.4F, CONTACT_SHARE=.6F;
    // fix-mobs-result.txt (mobfix): 65 mobs had both points; floor(65 * .9).
    private static final int MIN_MOBS=58;
    // Cross visits the dragon's multipart entities, not just its LivingEntity body.
    private static final Map<String,String> EXCEPTIONS=Map.of("minecraft:ender_dragon",
            "NTM наносит взрывной урон отдельным частям дракона; эталон по LivingEntity не повторяет этот обход");
    private static final Set<UUID> DONE=new HashSet<>();
    private static final Map<Integer,Integer> SHOTS=new ConcurrentHashMap<>(), HOLES=new ConcurrentHashMap<>();
    private static volatile long waiting;
    private static volatile int completed;
    private static volatile boolean worldChecked;
    private static boolean reported;
    private ExplosiveSmoke() {}
    private static final class Probe extends BulletBaseMK4Entity implements CollisionProbe {
        Probe(ServerLevel level,BulletConfig config){super(level,config,1,0,0,0);damage=10;tickCount=20;setDeltaMovement(0,0,1);}
        void impact(HitResult hit){onImpact(hit);}
    }
    private static void reset(LivingEntity target,Runnable ready) {
        ready.run();target.setHealth(1000);target.invulnerableTime=0;target.setDeltaMovement(Vec3.ZERO);
        // The plate count affects HEAT's second hurt. Plate identity does not affect DT.
        if(target instanceof com.hbm.entity.mob.glyphid.GlyphidEntity)target.getRandom().setSeed(71294L);
    }
    @SuppressWarnings("unchecked")
    private static ThreadLocal<Boolean> suppression() throws ReflectiveOperationException {
        var field=ExplosiveDamageBase.class.getDeclaredField("SUPPRESS");field.setAccessible(true);
        return (ThreadLocal<Boolean>)field.get(null);
    }
    private static float measure(ServerLevel level,LivingEntity target,BulletConfig config,HitResult hit,boolean original,Runnable ready) throws Exception {
        reset(target,ready);float before=target.getHealth();
        var bullet=new Probe(level,config);bullet.setPos(hit.getLocation().subtract(0,0,.1));
        var guard=suppression();boolean previous=guard.get();
        if(original)guard.set(true);
        try{bullet.impact(hit);return before-target.getHealth();}
        finally{guard.set(previous);bullet.discard();target.setDeltaMovement(Vec3.ZERO);}
    }
    // Run NTM's geometry without hurting anyone; keep the raw amount before defence.
    private static final class Sample extends WeaponExplosionEntityProcessor {
        final LivingEntity target;
        boolean reached;
        float amount, multiplier=1;
        Sample(LivingEntity target,boolean tiny) {
            super(tiny?.5:1,10);this.target=target;
            //? if >=26 {
            knockback(0);
            //?} else {
            /*setKnockback(0);
            *///?}
        }
        private void take(Entity entity,float raw) {
            if(entity==target){reached=true;amount=raw;multiplier=BlastParts.multiplier(entity);}
        }
        //? if >=26 {
        @Override public void attack(Entity entity,ComposableExplosion source,float raw){take(entity,raw);}
        void run(ComposableExplosion explosion){sweep(explosion);}
        //?} else {
        /*@Override public void attackEntity(Entity entity,ComposableExplosion source,float raw){take(entity,raw);}
        void run(ComposableExplosion explosion) {
            process(explosion,explosion.world,explosion.posX,explosion.posY,explosion.posZ,explosion.size);
        }
        *///?}
    }
    private static float expected(ServerLevel level,LivingEntity target,BulletConfig config,HitResult hit,Runnable ready) throws Exception {
        reset(target,ready);
        boolean tiny=config==XFactory10ga.g10_explosive || config==XFactory50.bmg50_he;
        boolean heat=config==XFactory40mm.g40_heat || config==XFactoryRocket.rocket_rpzb[1];
        boolean demo=config==XFactory40mm.g40_demo || config==XFactoryRocket.rocket_rpzb[2];
        boolean direct=hit instanceof EntityHitResult;
        float radius=tiny?(config==XFactory10ga.g10_explosive?1.5F:2F):heat?3.5F:5F;
        Vec3 centre=hit.getLocation();
        // Lego.tinyExplode offsets the centre towards the hit face, or up on entities.
        if(tiny) {
            Direction dir=hit instanceof BlockHitResult block?block.getDirection():Direction.UP;
            centre=centre.add(dir.getStepX()*.25,dir.getStepY()*.25,dir.getStepZ()*.25);
        }
        var explosion=new ComposableExplosion(level,centre.x,centre.y,centre.z,radius,null);
        var sample=new Sample(target,tiny);
        sample.run(explosion);
        reset(target,ready);float before=target.getHealth();
        var bullet=new Probe(level,config);bullet.setPos(hit.getLocation().subtract(0,0,.1));
        var guard=suppression();boolean previous=guard.get();guard.set(true);
        try {
            ExplosiveDamage.impact((ignoredBullet,ignoredHit)->{
                if(sample.reached) {
                    float area=sample.amount*BLAST_SHARE,m=sample.multiplier;
                    float raw=area+(direct?10*CONTACT_SHARE:0);
                    float multiplier=direct && raw>area && raw>0?(area*m+raw-area)/raw:m;
                    var source=StandHurts.explosive(level);
                    float dt=demo?0:config.armorThresholdNegation,dr=demo?0:config.armorPiercingPercent;
                    var blast=new ExplosiveDamage.Blast(ExplosiveDamage.current(),10,explosion);
                    BalanceFinal.blastAt(explosion,blast,target,direct,true,()->
                            BalanceArmor.withBlastPower(ExplosiveAmmo.heavy(config),ExplosiveAmmo.rocket(config)&&direct,true,raw,()->
                                    HeadDamage.attack(target,raw,multiplier,d->
                                            NtmHurt.attack(target,source,d,false,0,dt,dr))));
                } else if(direct) {
                    // ExplosiveDamage.finish: the visible point was outside the blast's entity box.
                    float raw=10*CONTACT_SHARE;
                    NtmHurt.attack(target,BulletConfig.getDamage(bullet,bullet.getThrower(),config.dmgClass),
                            raw,true,0,config.armorThresholdNegation,config.armorPiercingPercent);
                }
                // XFactory* HEAT: the blast first, then a separate penetrating contact hurt.
                if(heat && direct) {
                    boolean rocket=ExplosiveAmmo.rocket(config);
                    NtmHurt.attack(target,StandHurts.explosive(bullet),
                            30,true,.5,rocket?5:3,rocket?.2F:.15F);
                }
            },bullet,hit,false);
            return before-target.getHealth();
        } finally {guard.set(previous);bullet.discard();target.setDeltaMovement(Vec3.ZERO);}
    }
    private static void world(ServerLevel level,LivingEntity target,Vec3 body,Runnable ready,BiConsumer<Boolean,String> check) {
        // Only the unarmoured zombie is a numerical reference: other species have their own defence.
        if(!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString().equals("minecraft:zombie")) {
            check.accept(true,"обычный взрыв мира (сведения): числовой эталон — zombie без собственной защиты");return;
        }
        if(worldChecked)return;
        Boolean previous=BlastParts.stand;
        try {
            for(boolean parts:new boolean[]{false,true}) {
                reset(target,ready);float before=target.getHealth();BlastParts.stand=parts;
                var plain=new ComposableExplosion(level,body.x,body.y,body.z,3,null);
                NtmBlast.hurt(plain,new WeaponExplosionEntityProcessor(.5,10)).explode();
                float loss=before-target.getHealth();
                check.accept(parts?loss>=8.5F && loss<=11.5F:Math.abs(loss-10)<.15F,
                        "обычный взрыв мира не ослаблен (эталон zombie, части "+parts+"): "+loss);
            }
            worldChecked=true;
        } finally {BlastParts.stand=previous;reset(target,ready);}
    }
    static void run(ServerLevel level,LivingEntity target,Vec3 head,Vec3 body,Vec3 limb,Runnable ready,BiConsumer<Boolean,String> check) {
        if(!ENABLED || !DONE.add(target.getUUID()))return;
        waiting=System.nanoTime();
        if(head==null || limb==null) {
            check.accept(true,"взрывные (сведения): серия пропущена, нет проверенной головы или конечности");return;
        }
        String type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
        String exception=EXCEPTIONS.get(type);
        if(exception!=null){check.accept(true,"взрывные (сведения): серия пропущена: "+exception);return;}
        var armor=target.getAttribute(Attributes.ARMOR);double armorBefore=armor==null?0:armor.getBaseValue();
        var observer=level.getServer().getPlayerList().getPlayers().getFirst();
        var observerMode=observer.gameMode.getGameModeForPlayer();
        observer.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        if(armor!=null)armor.setBaseValue(0);
        var configs=new BulletConfig[]{XFactory10ga.g10_explosive,XFactory50.bmg50_he,
                XFactory40mm.g40_he,XFactory40mm.g40_heat,XFactory40mm.g40_demo,
                XFactoryRocket.rocket_rpzb[0],XFactoryRocket.rocket_rpzb[1],XFactoryRocket.rocket_rpzb[2]};
        try {
            for(var config:configs) {
                String name=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(config.ammoItem.get()).toString();
                Vec3[] points={body,head,limb};
                for(int i=0;i<3;i++) {
                    var hit=new EntityHitResult(target,points[i]);
                    float old=measure(level,target,config,hit,true,ready);
                    float expected=expected(level,target,config,hit,ready);
                    float actual=measure(level,target,config,hit,false,ready);
                    check.accept(Math.abs(actual-expected)<.15F,
                            "взрывные "+name+" "+(i==0?"тело":i==1?"голова":"конечность")+": исходный="+old+", новый="+actual+", ожидается="+expected);
                }
                check.accept(ExplosiveDamage.current()==null,"взрывные: контекст очищен после "+name);
            }
            for(Vec3 point:new Vec3[]{body,head,limb}) {
                var hit=new BlockHitResult(point,Direction.UP,BlockPos.containing(point),false);
                float old=measure(level,target,XFactory10ga.g10_explosive,hit,true,ready);
                float expected=expected(level,target,XFactory10ga.g10_explosive,hit,ready);
                float actual=measure(level,target,XFactory10ga.g10_explosive,hit,false,ready);
                check.accept(Math.abs(actual-expected)<.15F,
                        "непрямой взрыв: только 40% радиального урона без зон, исходный="+old+", новый="+actual+", ожидается="+expected);
            }
            world(level,target,body,ready,check);
            var pos=target.blockPosition().offset(12,1,0);
            for(int x=-2;x<=2;x++)for(int y=-1;y<=2;y++)level.setBlock(pos.offset(x,y,0),Blocks.BEDROCK.defaultBlockState(),3);
            int offset=0;
            for(var config:new BulletConfig[]{XFactory40mm.g40_he,XFactoryRocket.rocket_rpzb[0]}) {
                var block=pos.offset(offset++,0,0);var point=Vec3.atCenterOf(block).add(0,0,-.501);
                reset(target,ready);
                var bullet=new Probe(level,config);bullet.setPos(point.add(0,0,-.1));
                SHOTS.merge(config.id,1,Integer::sum);
                try {
                    bullet.impact(new BlockHitResult(point,Direction.NORTH,block,false));
                    check.accept(bullet.isRemoved(),"медленный снаряд взорвался на стене: "+config.id);
                } finally {bullet.discard();}
            }
            completed++;
        } catch(Throwable e){check.accept(false,"взрывные: исключение "+e);}
        finally{waiting=System.nanoTime();if(armor!=null)armor.setBaseValue(armorBefore);reset(target,ready);observer.setGameMode(observerMode);}
    }
    static void hole(BulletConfig config,float size) {
        if(!ENABLED || !ExplosiveAmmo.heavy(config))return;
        HOLES.merge(config.id,1,Integer::sum);
        ClientSmoke.check(size>=Config.scorchSize*1.2F-.001 && size<=Config.scorchSize*1.8F+.001,
                "серверный след ракеты/40мм создан, размер ×1,5 с обычным разбросом: "+size+", config="+config.id);
    }
    static boolean finish() {
        if(!ENABLED)return true;
        if(!reported && !SHOTS.equals(HOLES) && waiting!=0 && System.nanoTime()-waiting<5_000_000_000L)return false;
        if(!reported) {
            reported=true;
            ClientSmoke.check(completed>=MIN_MOBS,"взрывную серию прошли "+completed+" мобов, минимум "+MIN_MOBS);
            ClientSmoke.check(worldChecked,"обычный взрыв мира: выполнены обе проверки на эталоне zombie");
            Set<Integer> configs=Set.of(XFactory40mm.g40_he.id,XFactoryRocket.rocket_rpzb[0].id);
            ClientSmoke.check(SHOTS.keySet().equals(configs) && SHOTS.values().stream().allMatch(n->n>=1) && SHOTS.equals(HOLES),
                    "по одному следу на выстрел: выстрелы="+SHOTS+", следы="+HOLES);
        }
        return true;
    }
}
