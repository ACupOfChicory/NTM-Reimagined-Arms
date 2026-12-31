package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;

// a receiver's numbers the balance's gun lines change and turn back (BalanceGuns.sync)
@Mixin(value = Receiver.class, remap = false)
public interface ReceiverAccess {
    @Accessor("delayAfterFire_DNA")
    int ntmarms$delay();

    @Accessor("delayAfterFire_DNA")
    void ntmarms$setDelay(int v);

    @Accessor("refireOnHold_DNA")
    boolean ntmarms$auto();

    @Accessor("refireOnHold_DNA")
    void ntmarms$setAuto(boolean v);

    @Accessor("baseDamage_DNA")
    float ntmarms$damage();

    @Accessor("baseDamage_DNA")
    void ntmarms$setDamage(float v);

    @Accessor("magazine_DNA")
    IMagazine<?> ntmarms$magazine();
}
