package acup.gunfeel.ai;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import acup.gunfeel.DebugLog;
import acup.gunfeel.ai.pack.Action;
import acup.gunfeel.ai.pack.RaidBook;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** What an author's raid does as it comes and ends ("then": core's Action), for its player. */
final class AiDeeds implements Action.Deeds {
    private final ServerPlayer player;
    private final ServerLevel level;
    private final MinecraftServer server;

    AiDeeds(ServerPlayer player) {
        this.player = player;
        this.level = AiFacts.level(player);
        this.server = level.getServer();
    }

    @Override
    public void command(String line) {
        server.getCommands().performPrefixedCommand(AiRaids.source(player), line);
    }

    @Override
    public void function(String id) {
        if (server.getFunctions().get(Identifier.parse(id)).isEmpty()) DebugLog.LOGGER.warn("a raid's \"then\": there is no function {}", id);
        else command("function " + id);
    }

    @Override
    public void message(JsonElement text) {
        ComponentSerialization.CODEC.parse(level.registryAccess().createSerializationContext(JsonOps.INSTANCE), text)
                .resultOrPartial(why -> DebugLog.LOGGER.warn("a raid's \"then\": this is no message: {} ({})", text, why)).ifPresent(player::sendSystemMessage);
    }

    @Override
    public void loot(String table) {
        LootTable t = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(table)));
        if (t == LootTable.EMPTY) {
            DebugLog.LOGGER.warn("a raid's \"then\": there is no loot table {}", table);
            return;
        }
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, player.position()).withParameter(LootContextParams.THIS_ENTITY, player)
                .create(LootContextParamSets.GIFT);
        for (ItemStack s : t.getRandomItems(params)) if (!player.getInventory().add(s)) player.drop(s, false);
    }

    @Override
    public void tag(String name, boolean on) {
        if (on) player.addTag(name);
        else player.removeTag(name);
    }

    @Override
    public void raid(String id, long ticks, boolean check) {
        AiRaids.book(server).send(new RaidBook.Due(id, player.getStringUUID(), server.overworld().getGameTime() + Math.max(1, ticks), 0, check));
    }

    @Override
    public Object player() {
        return player;
    }

    @Override
    public Object level() {
        return level;
    }
}
