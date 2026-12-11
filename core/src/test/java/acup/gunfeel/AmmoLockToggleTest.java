package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

// The lock key (AmmoLockBase.toggle): AmmoLock.toggle's game calls in its order, logged.
class AmmoLockToggleTest {
    private final List<String> log = new ArrayList<>();
    private boolean isGun = true, hasPrimary = true, locked;
    /** each config's magazines: "belt..." a belt, "icon:x" one with an icon, else none */
    private List<List<String>> configs = List.of(List.of("mag", "belt:b", "icon:c"), List.of("icon:d"));

    private AmmoLockBase.Toggle toggle() {
        return (AmmoLockBase.Toggle) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {AmmoLockBase.Toggle.class}, (p, m, a) -> {
            String name = m.getName();
            switch (name) {
                case "mainHand" -> { return "stack"; }
                case "gun" -> { return isGun ? "gun" : null; }
                case "primary" -> { return hasPrimary ? "primary" : null; }
                case "locked" -> { return locked; }
                case "configCount" -> { return configs.size(); }
                case "magazines" -> {
                    log.add("magazines " + a[1]);
                    return configs.get((Integer) a[1]);
                }
                case "belt" -> { return ((String) a[0]).startsWith("belt"); }
                case "icon" -> {
                    log.add("icon " + a[0]);
                    String g = (String) a[0];
                    return g.contains(":") ? g.substring(g.indexOf(':') + 1) : null;
                }
                default -> {
                    StringBuilder b = new StringBuilder(name);
                    if (a != null) for (Object o : a) b.append(' ').append(o);
                    log.add(b.toString());
                    return null;
                }
            }
        });
    }

    @Test
    void onItTouchesTheBeltsAndTakesTheFirstIconOffItNamesNone() {
        AmmoLockBase.toggle("player", toggle());
        assertEquals(List.of("magazines 0", "icon mag", "beltType belt:b stack player", "icon belt:b", "magazines 1",
                "lock stack true", "next stack 0", "tell player true b"), log);
        log.clear();
        locked = true;
        AmmoLockBase.toggle("player", toggle());
        assertEquals(List.of("lock stack false", "next stack 0", "tell player false null"), log);
    }

    @Test
    void noGunOrNoMagazineNothing() {
        for (Map.Entry<Boolean, Boolean> c : List.of(Map.entry(false, true), Map.entry(true, false))) {
            isGun = c.getKey();
            hasPrimary = c.getValue();
            AmmoLockBase.toggle("player", toggle());
            assertEquals(List.of(), log);
        }
    }
}
