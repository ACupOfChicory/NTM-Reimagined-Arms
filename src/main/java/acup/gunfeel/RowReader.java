package acup.gunfeel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

public final class RowReader {
    private static final double NEAR = 1.25;
    private static final int MOST = 8, REMEMBERED = 512;

    private static final Set<List<String>> NOTHING = new LinkedHashSet<>();
    private static boolean busy;

    private RowReader() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            RowFile.close();
            byte[] key = RowStore.of(e.getServer()).key;
            if (key != null && RowFile.open(key)) RowParts.register();
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            RowFile.close();
            NOTHING.clear();
            busy = false;
        });
    }

    public static void landed(BulletBaseMK4Entity bullet, HitResult hit) {
        if (busy || hit.getType() != HitResult.Type.BLOCK || !(bullet.level() instanceof ServerLevel level)
                || !(bullet.getOwner() instanceof ServerPlayer player) || !plain(player.getMainHandItem()) || RowKeeper.has(player)) return;
        List<ItemEntity> group = group(level, hit.getLocation());
        List<String> things = things(group);
        if (things.isEmpty() || things.size() > MOST || NOTHING.contains(things)) return;
        busy = true;
        MinecraftServer server = level.getServer();
        CompletableFuture.supplyAsync(() -> RowFile.key(things), Util.backgroundExecutor()).whenCompleteAsync((key, failed) -> {
            busy = false;
            if (failed != null) DebugLog.LOGGER.warn("Rows were not read", failed);
            else if (key == null) {
                if (NOTHING.size() >= REMEMBERED) NOTHING.clear();
                NOTHING.add(things);
            } else if (things.equals(things(group))) opened(server, level, player, group, key);
        }, server);
    }

    private static boolean plain(ItemStack gun) {
        return RowFile.reads(BuiltInRegistries.ITEM.getKey(gun.getItem()).toString()) && !gun.has(StackRows.MARK.get());
    }

    private static List<ItemEntity> group(ServerLevel level, Vec3 at) {
        return level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(at, 2 * NEAR, 2 * NEAR, 2 * NEAR), e -> e.isAlive() && !e.getItem().isEmpty());
    }

    private static List<String> things(List<ItemEntity> group) {
        List<String> out = new ArrayList<>();
        for (ItemEntity e : group) {
            if (!e.isAlive()) continue;
            String name = BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).toString();
            for (int i = 0; i < e.getItem().getCount() && out.size() <= MOST; i++) out.add(name);
        }
        out.sort(null);
        return out;
    }

    private static void opened(MinecraftServer server, ServerLevel level, ServerPlayer player, List<ItemEntity> group, byte[] key) {
        ItemStack gun = player.getMainHandItem();
        if (player.isRemoved() || RowKeeper.has(player) || !plain(gun) || !RowFile.open(key)) return;
        String item = BuiltInRegistries.ITEM.getKey(gun.getItem()).toString();
        RowFile.Row row = StackRows.all().values().stream().filter(m -> m.gun().equals(item)).findFirst().orElse(null);
        RowStore save = RowStore.of(server);
        if (row == null) {
            if (save.key == null) RowFile.close();
            return;
        }
        RowParts.register();
        if (save.key == null) {
            save.key = key;
            save.setDirty();
        }
        for (ItemEntity e : group) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, e.getX(), e.getY() + 0.2, e.getZ(), 12, 0.15, 0.15, 0.15, 0.02);
            e.discard();
        }
        RowKeeper.strip(player, gun);
        gun.set(StackRows.MARK.get(), new StackRows.Mark(row.id(), 0, 0));
        RowKeeper.take(player, gun);
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6F, 0.7F);
    }
}
