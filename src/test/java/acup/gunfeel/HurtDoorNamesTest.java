package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.hbm.lib.ModDamageTypes;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageTypes;

/** The damage types the one door knows by name (HurtDoorBase.PAST, SELF) are this NTM's and this game's. */
class HurtDoorNamesTest {
    private static Set<String> names(Class<?> of) throws IllegalAccessException {
        Set<String> out = new HashSet<>();
        for (var f : of.getFields())
            if (Modifier.isStatic(f.getModifiers()) && f.get(null) instanceof ResourceKey<?> key) out.add(key.identifier().toString());
        return out;
    }

    @Test
    void allThere() throws Exception {
        Set<String> all = names(ModDamageTypes.class);
        all.addAll(names(DamageTypes.class));
        for (String name : HurtDoorBase.PAST) assertTrue(all.contains(name), name);
        for (String name : HurtDoorBase.SELF) assertTrue(all.contains(name), name);
    }
}
