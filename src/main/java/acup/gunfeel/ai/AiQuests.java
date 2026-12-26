package acup.gunfeel.ai;

import java.lang.reflect.Method;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.DebugLog;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

/**
 * Whether a player's team has done a quest of FTB Quests', asked by name (reflection): the mod is not needed to build
 * or to run this one. A chapter is done with the whole of it.
 */
final class AiQuests {
    static final boolean THERE = ModList.get().isLoaded("ftbquests");

    private static @Nullable Method instance, get, team, completed;
    private static boolean broken;

    private AiQuests() {
    }

    /** null: there is no such quest (or FTB Quests is not as this knows it: told once in the log) */
    static @Nullable Boolean done(ServerPlayer player, String id) {
        if (!THERE || broken) return null;
        try {
            if (completed == null) {
                String pkg = "dev.ftb.mods.ftbquests.quest.";
                Class<?> data = Class.forName(pkg + "TeamData");
                instance = Class.forName(pkg + "ServerQuestFile").getMethod("getInstance");
                get = Class.forName(pkg + "BaseQuestFile").getMethod("get", long.class);
                team = data.getMethod("get", Player.class);
                completed = data.getMethod("isCompleted", Class.forName(pkg + "QuestObject"));
            }
            Object file = instance.invoke(null);
            if (file instanceof Optional<?> o) file = o.orElse(null);
            Object quest = file == null ? null : get.invoke(file, Long.parseUnsignedLong(id, 16));
            Object of = quest == null ? null : team.invoke(null, player);
            return of == null ? null : (Boolean) completed.invoke(of, quest);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            broken = true;
            DebugLog.LOGGER.error("raids cannot ask FTB Quests: this version of it is not known", e);
            return null;
        }
    }
}
