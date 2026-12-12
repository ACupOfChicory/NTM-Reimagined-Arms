package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.config.RunningConfig.ConfigWrapper;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;

// a receiver's numbers the balance's gun lines change and turn back (BalanceGuns.sync), the raw fields
@Mixin(value = Receiver.class, remap = false)
public interface BalanceReceiver {
    @Accessor("delayAfterFire_DNA")
    int balance$delay();

    @Accessor("delayAfterFire_DNA")
    void balance$setDelay(int ticks);

    @Accessor("refireOnHold_DNA")
    boolean balance$auto();

    @Accessor("refireOnHold_DNA")
    void balance$setAuto(boolean auto);

    @Accessor("baseDamage_DNA")
    float balance$damage();

    @Accessor("baseDamage_DNA")
    void balance$setDamage(float damage);

    /** the number of hbmServer.json added to the base, null for a gun without one */
    @Accessor("baseDamageConfig_DNA")
    ConfigWrapper<Float> balance$config();

    @Accessor("magazine_DNA")
    IMagazine<?> balance$magazine();
}
