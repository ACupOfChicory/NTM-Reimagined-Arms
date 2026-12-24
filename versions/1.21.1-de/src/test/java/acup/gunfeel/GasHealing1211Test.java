package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

// What a mustard dose does to the healing on 1.21.1: the hunger bar's and a peaceful world's (in the player's aiStep here)
// are shut, the regeneration effect's held back, each where the game does it (mixinCheck holds the places against the
// game). On the way every healing goes only the hunger's is asked of: a potion of healing, a stimpak and NTM's medicine work
class GasHealing1211Test {
    @Test
    void onlyTheseAreAsked() throws Exception {
        Map<String, String> where = Map.of("MixinGasPeacefulHeal", "net/minecraft/world/entity/player/Player",
                "MixinGasRegeneration", "net/minecraft/world/effect/RegenerationMobEffect");
        String config;
        try (var in = GasHealing1211Test.class.getResourceAsStream("/ntmgunfeel-de-alpha.mixins.json")) {
            assertNotNull(in);
            config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (var e : where.entrySet()) {
            assertTrue(ClientClasses.calls(e.getValue()).stream().anyMatch(c -> c.endsWith(".heal(F)V")), e.getValue() + " heals");
            Set<String> ours = ClientClasses.calls("acup/gunfeel/mixin/mc/" + e.getKey());
            boolean effect = e.getKey().equals("MixinGasRegeneration");
            assertEquals(!effect, ours.contains("GasServer.noRegen(Lnet/minecraft/world/entity/LivingEntity;)Z"), e.getKey());
            assertEquals(effect, ours.contains("GasServer.regenerates(Lnet/minecraft/world/entity/LivingEntity;F)Z"), e.getKey());
            assertTrue(config.contains("\"mc." + e.getKey() + "\""), e.getKey() + " is in the config");
        }
        for (String m : Set.of("MixinGasFoodHeal", "MixinGasHeal")) assertTrue(config.contains("\"mc." + m + "\""), m + " is in the config");
        assertTrue(ClientClasses.calls("acup/gunfeel/mixin/mc/MixinGasFoodHeal").stream().anyMatch(c -> c.startsWith("GasServer.hungerOf(")), "whose hunger is counted");
        Set<String> heal = ClientClasses.calls("acup/gunfeel/mixin/mc/MixinGasHeal");
        assertTrue(heal.contains("GasServer.hungerShut(Lnet/minecraft/world/entity/LivingEntity;)Z"), heal::toString);
        assertFalse(heal.stream().anyMatch(c -> c.startsWith("GasServer.noRegen(") || c.startsWith("GasServer.regenerates(")), heal::toString);
        Set<String> setup = ClientClasses.calls("acup/gunfeel/gas/GasSetup");
        assertTrue(setup.stream().anyMatch(c -> c.startsWith("GasServer.milk(")), "the listeners are read");
        assertFalse(setup.stream().anyMatch(c -> c.startsWith("GasServer.noRegen(") || c.startsWith("GasServer.regenerates(") || c.startsWith("LivingHealEvent.")), setup::toString);
    }

    // the effect runs on the client too here: at a dose the client's own player is healed by its server alone, whose heals
    // are held back
    @Test
    void theClientsHeartsWaitForTheServer() throws Exception {
        assertTrue(ClientClasses.calls("acup/gunfeel/mixin/mc/MixinGasRegenerationClient").contains("GasClient.dose(I)F"));
        assertFalse(ClientClasses.calls("acup/gunfeel/mixin/mc/MixinGasRegeneration").stream().anyMatch(c -> c.startsWith("GasClient.")), "a server has no such class");
        try (var in = GasHealing1211Test.class.getResourceAsStream("/ntmgunfeel-de-alpha.mixins.json")) {
            assertNotNull(in);
            String config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(config.indexOf("\"mc.MixinGasRegenerationClient\"") > config.indexOf("\"client\""), "in the client's list");
        }
    }
}
