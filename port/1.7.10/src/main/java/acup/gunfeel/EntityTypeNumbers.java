package acup.gunfeel;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.player.EntityPlayer;

/**
 * The mod's own number of an entity type (EntityTypeTable). 1.7.10 has no type objects: a type is the entity's class,
 * every player's the one EntityPlayer, and what 26.2 has as types of their own but 1.7.10 as a flag on one class (the
 * wither skeleton, the zombie villager, the donkey...) is that type's 26.2 id. Numbers from 0, as the types are met.
 */
final class EntityTypeNumbers {
    /** a type: a Class, or the 26.2 id of a class's variant */
    private static final ConcurrentHashMap<Object, Integer> NUMBERS = new ConcurrentHashMap<>();
    /** the types by number (EntityTypeNames), written under add's lock */
    private static final ConcurrentHashMap<Integer, Object> TYPES = new ConcurrentHashMap<>();
    private static int next;

    private EntityTypeNumbers() {
    }

    static int number(Entity e) {
        return number(type(e));
    }

    static int number(Object type) {
        Integer n = NUMBERS.get(type);
        return n != null ? n : add(type);
    }

    private static Object type(Entity e) {
        if (e instanceof EntityPlayer) return EntityPlayer.class;
        Class<?> c = e.getClass();
        if (c == EntitySkeleton.class && ((EntitySkeleton) e).getSkeletonType() == 1) return "minecraft:wither_skeleton";
        if (c == EntityZombie.class && ((EntityZombie) e).isVillager()) return "minecraft:zombie_villager";
        if (c == EntityHorse.class) {
            switch (((EntityHorse) e).getHorseType()) {
                case 1: return "minecraft:donkey";
                case 2: return "minecraft:mule";
                case 3: return "minecraft:zombie_horse";
                case 4: return "minecraft:skeleton_horse";
                default: return c;
            }
        }
        return c;
    }

    private static synchronized int add(Object type) {
        Integer n = NUMBERS.get(type);
        if (n != null) return n;
        int m = next++;
        TYPES.put(m, type);
        NUMBERS.put(type, m);
        return m;
    }

    /** the type with this number, null for a number none has */
    static Object type(int number) {
        return TYPES.get(number);
    }
}
