package acup.ntmarms;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.NtmBullets;

/** The context lives only inside a bullet handler, not around every world explosion. */
public class ExplosiveDamageBase {
    public static final class Context {
        final Object bullet;
        final Object impact;
        boolean exploded;
        final int depth;
        Context(Object bullet,Object impact){this.bullet=bullet;this.impact=impact;this.depth=DEPTH.get();}
    }
    public static final class Blast {
        final Context context;
        final float base;
        final Object explosion;
        boolean contactPaid;
        Blast(Context context,float base,Object explosion){this.context=context;this.base=base;this.explosion=explosion;}
    }
    private static final ThreadLocal<Context> CURRENT=new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SUPPRESS=ThreadLocal.withInitial(()->false);
    private static final ThreadLocal<Integer> DEPTH=ThreadLocal.withInitial(()->0);
    protected ExplosiveDamageBase() {}
    private static final class ShotsPort {
        static final ExplosiveShots SHOTS=CoreServices.load(ExplosiveShots.class,ExplosiveShots.MISSING);
        static final NtmBullets BULLETS=CoreServices.load(NtmBullets.class,NtmBullets.MISSING);
    }
    public static boolean suppressed(){return SUPPRESS.get();}
    public static Context current(){return CURRENT.get();}
    /** the bullet whose impact is being dealt now (an explosive bullet's blast comes with no bullet of its own), or null */
    public static Object bulletNow(){var c=CURRENT.get();return c==null?null:c.bullet;}
    /** the impact (its hit) whose blast is under way, or null */
    public static Object impactNow(){var c=CURRENT.get();return c==null?null:c.impact;}
    /** the creature the bullet whose impact is being dealt now struck, or null (a block, none) */
    public static Object struckNow(){return struckNow(ShotsPort.SHOTS);}
    static Object struckNow(ExplosiveShots shots){var c=CURRENT.get();return c!=null?shots.struck(c.impact):null;}
    public static boolean impact(BiConsumer<Object,Object> callback,Object bullet,Object hit,boolean announce){
        return impact(callback,bullet,hit,announce,ShotsPort.SHOTS,ShotsPort.BULLETS);
    }
    static boolean impact(BiConsumer<Object,Object> callback,Object bullet,Object hit,boolean announce,ExplosiveShots shots,NtmBullets bullets){
        if(shots.client(bullet)){callback.accept(bullet,hit);return false;}
        int previousDepth=DEPTH.get();
        var previous=CURRENT.get();CURRENT.set(new Context(bullet,hit));
        try {
            callback.accept(bullet,hit);
            // Only an actually triggered fuze: no hole on a bounce or thrower protection.
            // ... and not on water (the surface fuze's hit)
            if(announce && bullets.removed(bullet) && shots.heavy(bullets.config(bullet)))return shots.hole(bullet,hit);
            return false;
        } finally {DEPTH.set(previousDepth);if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
    public static void update(Consumer<Object> callback,Object bullet){update(callback,bullet,ShotsPort.SHOTS);}
    static void update(Consumer<Object> callback,Object bullet,ExplosiveShots shots){
        if(shots.client(bullet)){callback.accept(bullet);return;}
        var previous=CURRENT.get();CURRENT.set(new Context(bullet,null));
        int previousDepth=DEPTH.get();
        try{callback.accept(bullet);}finally{DEPTH.set(previousDepth);if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
    public static void enter(){if(CURRENT.get()!=null)DEPTH.set(DEPTH.get()+1);}
    public static void exit(){if(CURRENT.get()!=null)DEPTH.set(Math.max(0,DEPTH.get()-1));}
    public static Blast bind(Object explosion,float base){return bind(explosion,base,ShotsPort.SHOTS,ShotsPort.BULLETS);}
    static Blast bind(Object explosion,float base,ExplosiveShots shots,NtmBullets bullets){
        var context=CURRENT.get();
        if(context==null || suppressed() || DEPTH.get()!=context.depth || bullets.config(context.bullet)==null
                || bullets.level(context.bullet)!=shots.world(explosion) || shots.thrower(context.bullet)!=shots.exploder(explosion))return null;
        context.exploded=true;return new Blast(context,base,explosion);
    }
    /** the round or bullet the blast is bound to (its impact set it off), or null */
    public static Object bulletOf(Blast blast){return blast==null?null:blast.context.bullet;}
    /** the blast's round struck {@code target} and its contact is not paid yet (call before damage()) */
    public static boolean struck(Blast blast,Object target){return struck(blast,target,ShotsPort.SHOTS);}
    static boolean struck(Blast blast,Object target,ExplosiveShots shots){
        if(blast==null || blast.contactPaid)return false;
        Object hit=shots.struck(blast.context.impact);return hit!=null && hit==target;
    }
    /** the blast is a launcher's round's (40 mm, rocket), not an explosive bullet's */
    public static boolean launched(Blast blast){return launched(blast,ShotsPort.SHOTS,ShotsPort.BULLETS);}
    static boolean launched(Blast blast,ExplosiveShots shots,NtmBullets bullets){return blast!=null && shots.heavy(bullets.config(blast.context.bullet));}
    /** a rocket's blast on the creature the rocket struck, before its contact share is paid (BalanceArmor's power by tier) */
    public static boolean rocketDirect(Blast blast,Object target){return rocketDirect(blast,target,ShotsPort.SHOTS,ShotsPort.BULLETS);}
    static boolean rocketDirect(Blast blast,Object target,ExplosiveShots shots,NtmBullets bullets){
        if(blast==null || blast.contactPaid || !shots.rocket(bullets.config(blast.context.bullet)))return false;
        Object hit=shots.struck(blast.context.impact);return hit!=null && hit==target;
    }
    /** a blast with no bound bullet: none being dealt (a hand grenade), or the bullet now is a launcher's round */
    public static boolean launchedNow(){return launchedNow(ShotsPort.SHOTS,ShotsPort.BULLETS);}
    static boolean launchedNow(ExplosiveShots shots,NtmBullets bullets){var c=CURRENT.get();return c==null || shots.heavy(bullets.config(c.bullet));}
    /**
     * the blast is a turret's round's and {@code target} no player, or a player's behind the one door (its rule has the
     * round's hit and blast): NTM's damage whole, nothing split off for the contact
     */
    public static boolean ntms(Blast blast,Object target){return ntms(blast,target,PLAYER);}
    private static final Predicate<Object> PLAYER=target->BalanceFinalBase.ShotsPort.READS.playerEntity(target) || HurtDoorBase.on() && ShotsPort.SHOTS.person(target);
    static boolean ntms(Blast blast,Object target,Predicate<Object> player){
        if(blast==null)return false;
        boolean turret=BalanceFinalBase.ofTurret(blast.context.bullet);
        return HurtDoorBase.on()?turret || player.test(target):turret && !player.test(target);
    }
    /**
     * the blast of an explosive cartridge, a launcher's round or the GL-54's grenade ({@code explosive}: of the explosive
     * class, not a Shredder's flash) on one its round has not {@code struck}, no player: NTM's damage by the distance whole, no contact's share kept back
     */
    public static boolean near(Blast blast,Object target,boolean struck,boolean explosive){return near(blast,target,struck,explosive,ShotsPort.SHOTS,ShotsPort.BULLETS,PLAYER);}
    static boolean near(Blast blast,Object target,boolean struck,boolean explosive,ExplosiveShots shots,NtmBullets bullets,Predicate<Object> player){
        return blast!=null && !struck && explosive && shots.wholeBlast(bullets.config(blast.context.bullet)) && !player.test(target);
    }
    /** the blast's share of an explosive bullet's damage, out of NTM's {@code original} */
    public static float area(float original){return ExplosiveRule.area(original);}
    public static float damage(Blast blast,Object target,float original){return damage(blast,target,original,ShotsPort.SHOTS);}
    static float damage(Blast blast,Object target,float original,ExplosiveShots shots){return damage(blast,target,original,shots,PLAYER);}
    static float damage(Blast blast,Object target,float original,ExplosiveShots shots,Predicate<Object> player){
        if(blast==null || ntms(blast,target,player))return original;
        Object hit=shots.struck(blast.context.impact);
        boolean direct=hit!=null && hit==target && !blast.contactPaid;
        // a blast hits no part of the body: no head's or limb's multiplier
        if(direct)blast.contactPaid=true;
        float base=blast.base*ExplosiveRule.onSelf(target==shots.exploder(blast.explosion));
        return ExplosiveRule.total(original,base,1,direct);
    }
    public static boolean attack(Object target,Object source,float damage,boolean first,boolean second,double knockback,float threshold,float piercing){
        return attack(target,source,damage,first,second,knockback,threshold,piercing,ShotsPort.SHOTS);
    }
    static boolean attack(Object target,Object source,float damage,boolean first,boolean second,double knockback,float threshold,float piercing,ExplosiveShots shots){
        boolean previous=SUPPRESS.get();SUPPRESS.set(true);
        try{return shots.attack(target,source,damage,first,second,knockback,threshold,piercing);}
        finally{SUPPRESS.set(previous);}
    }
    public static void finish(Blast blast){finish(blast,ShotsPort.SHOTS);}
    static void finish(Blast blast,ExplosiveShots shots){finish(blast,shots,PLAYER);}
    static void finish(Blast blast,ExplosiveShots shots,Predicate<Object> player){
        if(blast==null || blast.contactPaid)return;
        Object target=shots.struck(blast.context.impact);
        if(target==null || !shots.living(target) || !shots.alive(target) || ntms(blast,target,player))return;
        // A large model's visible part can be outside the vanilla blast box.
        blast.contactPaid=true;var bullet=blast.context.bullet;
        float damage=blast.base*ExplosiveRule.CONTACT;
        shots.contact(bullet,target,damage);
    }
}
