package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** 1.7.10's entities for core (EntityView): a level's, by the game's own lookups. No spectators on 1.7.10 to leave out. */
public final class LevelEntities implements EntityView {
    private final World level;

    public LevelEntities(World level) {
        this.level = level;
    }

    /** core's EntityViews (Worlds.entities): a server level's; another (a client's) refused by name */
    public static EntityView ofServer(Object level) {
        if (!(level instanceof WorldServer s))
            throw new IllegalArgumentException("Worlds.entities: server levels only, not " + (level == null ? "null" : level.getClass().getName()));
        return new LevelEntities(s);
    }

    @Override
    public @Nullable Body byId(int id) {
        Entity e = level.getEntityByID(id);
        return e == null ? null : EntityBody.of(e);
    }

    private static int give(List<?> found, Body[] out) {
        int n = found.size();
        if (n > out.length) return -n;
        for (int i = 0; i < n; i++) out[i] = EntityBody.of((Entity) found.get(i));
        return n;
    }

    @Override
    public int players(Body[] out) {
        return give(level.playerEntities, out);
    }

    @Override
    public int near(int kind, double x0, double y0, double z0, double x1, double y1, double z1, Body[] out) {
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x0, y0, z0, x1, y1, z1);
        switch (kind) {
            case LIVING: return give(level.getEntitiesWithinAABB(EntityLivingBase.class, box), out);
            case MOB: return give(level.getEntitiesWithinAABB(EntityLiving.class, box), out);
            // no one class for them: arrows, what is thrown and NTM's bullets are IProjectile, fireballs are not
            case PROJECTILE: return give(level.selectEntitiesWithinAABB(Entity.class, box, e -> e instanceof IProjectile || e instanceof EntityFireball), out);
            default: throw new IllegalArgumentException("kind " + kind);
        }
    }

    @Override
    public int tagged(String tag, Body[] out) {
        int n = 0;
        for (Object o : level.loadedEntityList) {
            if (!(o instanceof EntityLivingBase e)) continue;
            Body b = EntityBody.of(e);
            if (!b.tagged(tag)) continue;
            if (n < out.length) out[n] = b;
            n++;
        }
        return n > out.length ? -n : n;
    }
}
