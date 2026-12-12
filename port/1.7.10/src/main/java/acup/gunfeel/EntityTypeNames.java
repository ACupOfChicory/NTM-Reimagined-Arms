package acup.gunfeel;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import acup.gunfeel.host.EntityTypeTable;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntitySilverfish;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySpider;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;

/**
 * 1.7.10's EntityTypeTable: a type's name as 26.2 writes it ("Ozelot" is minecraft:ocelot, NTM's "hbm.entity_x" is
 * hbm:entity_x), kept once worked out; the entity type tags, which 1.7.10 has not, for the kinds its classes tell.
 */
final class EntityTypeNames implements EntityTypeTable {
    /** vanilla's names of 1.7.10 that are not 26.2's in lower case with underscores */
    private static final Map<String, String> VANILLA = new HashMap<>();

    static {
        String[] names = {"XPOrb", "experience_orb", "Fireball", "fireball", "ThrownEnderpearl", "ender_pearl", "EyeOfEnderSignal", "eye_of_ender",
                "ThrownPotion", "potion", "ThrownExpBottle", "experience_bottle", "PrimedTnt", "tnt", "FallingSand", "falling_block",
                "FireworksRocketEntity", "firework_rocket", "Boat", "oak_boat", "MinecartRideable", "minecart", "MinecartChest", "chest_minecart",
                "MinecartFurnace", "furnace_minecart", "MinecartTNT", "tnt_minecart", "MinecartHopper", "hopper_minecart",
                "MinecartSpawner", "spawner_minecart", "MinecartCommandBlock", "command_block_minecart", "PigZombie", "zombified_piglin",
                "LavaSlime", "magma_cube", "WitherBoss", "wither", "MushroomCow", "mooshroom", "SnowMan", "snow_golem", "Ozelot", "ocelot",
                "VillagerGolem", "iron_golem", "EntityHorse", "horse", "EnderCrystal", "end_crystal"};
        for (int i = 0; i < names.length; i += 2) VANILLA.put(names[i], names[i + 1]);
    }

    private final ConcurrentHashMap<Integer, String> names = new ConcurrentHashMap<>();

    @Override
    public String name(int type) {
        String n = names.get(type);
        if (n != null) return n;
        Object t = EntityTypeNumbers.type(type);
        if (t == null) throw new IllegalArgumentException("no entity type has number " + type);
        String made = t instanceof Class<?> c ? name(c, EntityList.classToStringMapping.get(c)) : (String) t;
        String there = names.putIfAbsent(type, made);
        return there == null ? made : there;
    }

    /** the id of a class the game registered as {@code registered} (null: not at all, by the class's own name then) */
    static String name(Class<?> type, Object registered) {
        if (type == EntityPlayer.class) return "minecraft:player";
        if (registered == null) return "unregistered:" + type.getSimpleName().toLowerCase(Locale.ROOT);
        String raw = registered.toString();
        // a mod's: "<modid>.<name>" (EntityRegistry.registerModEntity)
        int dot = raw.indexOf('.');
        if (dot > 0) return (raw.substring(0, dot) + ":" + raw.substring(dot + 1)).toLowerCase(Locale.ROOT);
        String own = VANILLA.get(raw);
        return "minecraft:" + (own != null ? own : raw.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean tagged(int type, String tag) {
        Object t = EntityTypeNumbers.type(type);
        if (t == null) throw new IllegalArgumentException("no entity type has number " + type);
        switch (tag) {
            case "minecraft:skeletons": return is(t, EntitySkeleton.class) || t.equals("minecraft:wither_skeleton") || t.equals("minecraft:skeleton_horse");
            case "minecraft:zombies": return is(t, EntityZombie.class) || t.equals("minecraft:zombie_villager") || t.equals("minecraft:zombie_horse");
            case "minecraft:undead": return is(t, EntityWither.class) || tagged(type, "minecraft:skeletons") || tagged(type, "minecraft:zombies");
            case "minecraft:arthropod": return is(t, EntitySpider.class) || is(t, EntitySilverfish.class);
            case "minecraft:arrows": return is(t, EntityArrow.class);
            default: return false;
        }
    }

    private static boolean is(Object type, Class<? extends Entity> of) {
        return type instanceof Class<?> c && of.isAssignableFrom(c);
    }
}
