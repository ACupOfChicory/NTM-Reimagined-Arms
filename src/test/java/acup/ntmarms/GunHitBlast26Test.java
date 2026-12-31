package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.hbm.items.weapon.sedna.DamageSourceSedna;
import com.hbm.lib.ModifiedDamageSource;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.host.Body;
import acup.ntmarms.mixin.MixinExplosiveProcessor;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;

/** A weapon's blast has the damage source of a bullet since NTM NEXT 1.1.0, and must still throw a player back. */
class GunHitBlast26Test {
    private static sun.misc.Unsafe unsafe;

    /** A player who only tells whether the hurt that came was held still. */
    private abstract static class Hit extends ServerPlayer implements BodyOwner {
        private List<Boolean> still;
        private ServerLevel in;

        private Hit() {
            super(null, null, null, null);
        }

        @Override
        public Body ntmarms$body() {
            return new EntityBody(this);
        }

        @Override
        public ServerLevel level() {
            return in;
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
            still.add(GunHit.still(this, source));
            return true;
        }
    }

    private static final class Struck extends Hit {
    }

    private static final class Processor extends MixinExplosiveProcessor {
    }

    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
        // the game's registries without a game: a loader in production with no mods (as NtmHurt26Test)
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field now = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {now, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) now.get(null);
        Object was = current.get(), loader = unsafe.allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
    }

    private static Struck player() throws Exception {
        Struck p = (Struck) unsafe.allocateInstance(Struck.class);
        ((Hit) p).still = new ArrayList<>();
        ((Hit) p).in = (ServerLevel) unsafe.allocateInstance(ServerLevel.class);
        return p;
    }

    // as BulletConfig.getDamage makes it, for a blast and for a turret's round alike; "electric" for the Tesla's
    private static DamageSource sedna(String type) {
        return new DamageSourceSedna(Holder.direct(new DamageType(type, 0F)));
    }

    @Test
    void theBlastThrowsBackAndTheRoundDoesNot() throws Exception {
        for (String type : new String[] {"explosive", "electric", "laser"}) {
            Struck p = player();
            DamageSource source = ModifiedDamageSource.of(sedna(type), true, 0, 0F, 0F);
            assertTrue(GunHit.still(p, source), type + ": a round, a beam, a fragment");
            // the blast's hurt as NTM's processor asks for it, through the mod's handler
            Method m = null;
            for (Method x : MixinExplosiveProcessor.class.getDeclaredMethods()) if (x.getName().equals("ntmarms$damage")) m = x;
            m.setAccessible(true);
            Operation<Boolean> ntms = args -> ((LivingEntity) args[0]).hurtServer((ServerLevel) args[1], (DamageSource) args[2], (float) args[3]);
            assertEquals(true, m.invoke(new Processor(), p, p.level(), source, 5F, ntms));
            assertEquals(List.of(false), ((Hit) p).still, type + ": the blast");
            assertTrue(GunHit.still(p, source), type + ": the round after the blast");
        }
    }

    @Test
    void aBlastThatFailsLeavesNoMark() {
        assertThrows(IllegalStateException.class, () -> GunHit.blast(() -> {
            throw new IllegalStateException();
        }));
        assertTrue(GunHit.gun(sedna("explosive")));
    }

    @Test
    void aBlastWithinABlastKeepsTheMark() {
        assertTrue(GunHit.blast(() -> {
            GunHit.blast(() -> true);
            return !GunHit.gun(sedna("explosive"));
        }));
        assertFalse(GunHit.gun(null));
    }
}
