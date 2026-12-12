package acup.gunfeel;

import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/** Stub: the hitboxes by the mobs' models are the server side's part. Only the game's own boxes until it is here. */
public final class ModelHits {
    private ModelHits() {
    }

    public static List<Entity> candidates(World level, @Nullable Entity except, List<Entity> original, AxisAlignedBB area, Predicate<Entity> filter) {
        return original;
    }
}
