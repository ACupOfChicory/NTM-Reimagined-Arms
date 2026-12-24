package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

// What a mustard dose shuts of the healing on 1.21.1: the hunger bar's, a peaceful world's (in the player's aiStep here)
// and the regeneration effect's, each where the game does it (mixinCheck holds the places against the game), and nothing
// on the way every healing goes: a potion of healing, a stimpak and NTM's medicine work
class GasHealing1211Test {
    @Test
    void onlyTheThreeAreAsked() throws Exception {
        Map<String, String> where = Map.of("MixinGasFoodHeal", "net/minecraft/world/food/FoodData", "MixinGasPeacefulHeal", "net/minecraft/world/entity/player/Player",
                "MixinGasRegeneration", "net/minecraft/world/effect/RegenerationMobEffect");
        String config;
        try (var in = GasHealing1211Test.class.getResourceAsStream("/ntmgunfeel-de-alpha.mixins.json")) {
            assertNotNull(in);
            config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (var e : where.entrySet()) {
            assertTrue(ClientClasses.calls(e.getValue()).stream().anyMatch(c -> c.endsWith(".heal(F)V")), e.getValue() + " heals");
            assertTrue(ClientClasses.calls("acup/gunfeel/mixin/mc/" + e.getKey()).contains("GasServer.noRegen(Lnet/minecraft/world/entity/LivingEntity;)Z"), e.getKey());
            assertTrue(config.contains("\"mc." + e.getKey() + "\""), e.getKey() + " is in the config");
        }
        Set<String> setup = ClientClasses.calls("acup/gunfeel/gas/GasSetup");
        assertTrue(setup.stream().anyMatch(c -> c.startsWith("GasServer.milk(")), "the listeners are read");
        assertFalse(setup.stream().anyMatch(c -> c.startsWith("GasServer.noRegen(") || c.startsWith("LivingHealEvent.")), setup::toString);
    }
}
