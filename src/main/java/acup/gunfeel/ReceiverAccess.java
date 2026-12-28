package acup.gunfeel;

//? if >=26 {
import com.hbm.items.weapon.sedna.mags.Magazine;

/**
 * A receiver's numbers the balance's gun lines change and turn back (BalanceGuns.sync), without weapon mods. NTM NEXT's
 * receiver has no fields to write to: MixinReceiver, ReceiverChange. 1.21.1 has an accessor of the same name.
 */
public interface ReceiverAccess {
    int gunfeel$delay();

    void gunfeel$setDelay(int v);

    boolean gunfeel$auto();

    void gunfeel$setAuto(boolean v);

    float gunfeel$damage();

    void gunfeel$setDamage(float v);

    Magazine<?> gunfeel$magazine();

    /** none of its numbers changed any more */
    void gunfeel$own();

    /** whether the world's data gives it another damage than NTM does */
    boolean gunfeel$changedByData();

    /** how many times NTM's own damage the world's data gives it, 1 for none */
    double gunfeel$timesByData();
}
//?}
