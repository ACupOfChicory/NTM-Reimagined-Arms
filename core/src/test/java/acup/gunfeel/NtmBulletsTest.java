package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmBullets;

class NtmBulletsTest {
    @Test
    void missingThrowsForEveryQuestion() {
        for (Object e : new Object[] {null, new Object()}) {
            assertThrows(UnsupportedOperationException.class, () -> NtmBullets.MISSING.shooter(e));
            assertThrows(UnsupportedOperationException.class, () -> NtmBullets.MISSING.capProjectile(e));
            assertThrows(UnsupportedOperationException.class, () -> NtmBullets.MISSING.pellet(e));
        }
        // the bullet entity's own operations (WaterTickBase): every one throws there too
        for (var m : NtmBullets.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            Object[] args = new Object[m.getParameterCount()];
            Class<?>[] types = m.getParameterTypes();
            for (int i = 0; i < types.length; i++)
                args[i] = types[i] == double.class ? (Object) 0.0 : types[i] == float.class ? (Object) 0F : new Object();
            var thrown = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> m.invoke(NtmBullets.MISSING, args), m.getName());
            org.junit.jupiter.api.Assertions.assertInstanceOf(UnsupportedOperationException.class, thrown.getCause(), m.getName());
        }
    }

    @Test
    void opaqueEntitiesAndNullableBodiesPassThroughTheContract() {
        Object entity = new Object();
        Body body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class},
                (proxy, method, args) -> { throw new AssertionError("unexpected body read: " + method); });
        List<String> calls = new ArrayList<>();
        NtmBullets fake = new NtmBullets() {
            @Override public Body shooter(Object e) {
                calls.add("shooter");
                return e == entity ? body : null;
            }
            @Override public boolean capProjectile(Object e) {
                calls.add("capProjectile");
                return e == entity;
            }
            @Override public boolean pellet(Object e) {
                calls.add("pellet");
                return e == entity;
            }
        };
        assertSame(body, fake.shooter(entity));
        assertNull(fake.shooter(null));
        assertTrue(fake.capProjectile(entity));
        assertFalse(fake.capProjectile(new Object()));
        assertTrue(fake.pellet(entity));
        assertFalse(fake.pellet(new Object()));
        assertEquals(List.of("shooter", "shooter", "capProjectile", "capProjectile", "pellet", "pellet"), calls);
    }
}
