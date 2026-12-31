package acup.ntmarms;

//? if >=26 {
import com.hbm.items.weapon.sedna.mags.Magazine;

/**
 * A receiver's numbers the balance's gun lines change and turn back (BalanceGuns.sync), without weapon mods. NTM NEXT's
 * receiver has no fields to write to: MixinReceiver, ReceiverChange. 1.21.1 has an accessor of the same name.
 */
public interface ReceiverAccess {
    int ntmarms$delay();

    void ntmarms$setDelay(int v);

    boolean ntmarms$auto();

    void ntmarms$setAuto(boolean v);

    float ntmarms$damage();

    void ntmarms$setDamage(float v);

    Magazine<?> ntmarms$magazine();

    /** none of its numbers changed any more */
    void ntmarms$own();

    /** whether the world's data gives it another damage than NTM does */
    boolean ntmarms$changedByData();

    /** how many times NTM's own damage the world's data gives it, 1 for none */
    double ntmarms$timesByData();
}
//?}
