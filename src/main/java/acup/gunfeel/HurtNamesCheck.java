package acup.gunfeel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.gunfeel.compat.Feature;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** At a server's start: what the one balance's numbers name and this NTM lacks (HurtNames), one line of the log. */
final class HurtNamesCheck {
    private HurtNamesCheck() {
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("ntm-gunfeel");
    private static boolean told;

    // Lines for another version of the game: the guns of X5911's jetpack are 1.7.10's, copper and spears 26.2's.
    //? if >=26 {
    private static final Set<String> ELSEWHERE = Set.of("shot jet_lmg", "shot jet_hmg", "shot jet_laser", "shot jet_rocket", "shot jet_bomb");
    //?} else {
    /*private static final Set<String> ELSEWHERE = Set.of("shot jet_lmg", "shot jet_hmg", "shot jet_laser", "shot jet_rocket", "shot jet_bomb",
            "set copper", "blade copper_sword", "blade copper_axe", "blade copper_spear", "blade wooden_spear", "blade stone_spear", "blade iron_spear",
            "blade golden_spear", "blade diamond_spear", "blade netherite_spear");
    *///?}

    static void register() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            if (told || !Feature.BALANCE.on()) return;
            told = true;
            try {
                List<String> lost = HurtNames.lost(rows(), new Game(), ELSEWHERE);
                if (lost.isEmpty()) LOGGER.info("the balance: this NTM has everything its numbers name");
                else LOGGER.info("the balance: this NTM lacks {} of what its numbers name: {}", lost.size(), String.join(", ", lost));
            } catch (IOException | RuntimeException ex) {
                LOGGER.warn("the balance: its names are not checked", ex);
            }
        });
    }

    private static List<String> rows() throws IOException {
        try (InputStream in = HurtNames.class.getResourceAsStream(HurtNames.TABLE)) {
            if (in == null) throw new IOException("no " + HurtNames.TABLE);
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList();
        }
    }

    private static final class Game implements HurtNames.Has {
        private final Set<String> items = new HashSet<>(), sets = new HashSet<>(), mobs = new HashSet<>(), turrets = new HashSet<>(), rounds = new HashSet<>(),
                grenades = new HashSet<>();
        private final Map<String, Set<String>> guns = new HashMap<>();

        Game() {
            for (Item item : BuiltInRegistries.ITEM) {
                String path = BuiltInRegistries.ITEM.getKey(item).getPath();
                items.add(path);
                String set = HurtNumbers.setName(path);
                if (set != null) sets.add(set);
                String gun = item instanceof GunBaseNTItem ? BalanceFinal.gunName(item) : null;
                if (gun != null) guns.put(gun, shots(gun, item));
            }
            for (Identifier id : BuiltInRegistries.ENTITY_TYPE.keySet()) mobs.add(id.getPath());
            for (Identifier id : BuiltInRegistries.BLOCK.keySet()) if (id.getPath().startsWith("turret_")) turrets.add(id.getPath().substring(7));
            for (BulletConfig round : BulletConfig.configs) rounds.add(BalanceFinal.ammoName(round));
            rounds.addAll(TurretHits.siegeRounds());
            // no round of NTM's list is called so: a charge let go, an arc
            rounds.add(BalanceFinalBase.CHARGED);
            rounds.add("ni4ni_arc");
            for (EnumGrenadeFilling filling : EnumGrenadeFilling.values()) grenades.add(filling.name().toLowerCase(Locale.ROOT));
        }

        private static Set<String> shots(String gun, Item item) {
            Set<String> out = new HashSet<>();
            for (Object round : BalanceGunsBase.ammoOf(item, new ItemStack(item), new HashMap<>(), new BalanceGuns.Reads()))
                out.add(HurtWhat.shot(gun + '.' + BalanceFinal.ammoName((BulletConfig) round), false, false).ammo());
            return out;
        }

        @Override public boolean item(String path) {
            return items.contains(path);
        }

        @Override public boolean set(String name) {
            return sets.contains(name);
        }

        @Override public boolean mob(String path) {
            return mobs.contains(path);
        }

        @Override public boolean grenade(String filling) {
            return grenades.contains(filling);
        }

        @Override public boolean gun(String name) {
            return guns.containsKey(name);
        }

        @Override public boolean shot(String gun, String round) {
            return guns.getOrDefault(gun, Set.of()).contains(round) || rounds.contains(round);
        }

        @Override public boolean turret(String name) {
            return turrets.contains(name);
        }

        @Override public boolean round(String name) {
            return rounds.contains(name);
        }
    }
}
