package acup.gunfeel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

// 1.21.1 only: with -Dntmgunfeel.recipeCheck=true (runServer -PrecipeCheck) the started server reads every recipe the
// mod's jar has (data/<ns>/recipe/**, as data1211 turned them) by 1.21.1's Recipe.CODEC, its conditions by
// ICondition.LIST_CODEC, those a condition leaves out of the game too (a recipe left out is never parsed, so the game's
// own "Couldn't parse" misses it); logs each failure and "recipe check: <n> read, <m> failed", then stops the server
@EventBusSubscriber(modid = "ntmgunfeel")
public final class RecipeReadCheck {
    private static final Logger LOG = LoggerFactory.getLogger("ntmgunfeel/recipe check");

    private RecipeReadCheck() {
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        if (!Boolean.getBoolean("ntmgunfeel.recipeCheck")) return;
        MinecraftServer server = e.getServer();
        RegistryOps<JsonElement> ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Path data = ModList.get().getModFileById("ntmgunfeel").getFile().findResource("data");
        int read = 0;
        List<String> failed = new ArrayList<>();
        try (Stream<Path> files = Files.walk(data)) {
            for (Iterator<Path> it = files.sorted().iterator(); it.hasNext(); ) {
                Path f = it.next();
                String rel = data.relativize(f).toString().replace('\\', '/');
                if (!rel.endsWith(".json") || !rel.matches("[^/]+/recipe/.+")) continue;
                String error;
                try (Reader r = Files.newBufferedReader(f)) {
                    JsonObject json = GsonHelper.parse(r);
                    JsonElement conditions = json.remove("neoforge:conditions");
                    error = conditions == null ? null
                            : ICondition.LIST_CODEC.parse(ops, conditions).error().map(x -> "conditions: " + x.message()).orElse(null);
                    if (error == null) error = Recipe.CODEC.parse(ops, json).error().map(x -> x.message()).orElse(null);
                } catch (RuntimeException | IOException x) {
                    error = x.toString();
                }
                if (error == null) read++;
                else failed.add(rel + ": " + error);
            }
        } catch (IOException x) {
            failed.add("data: " + x);
        }
        for (String f : failed) LOG.error("recipe check: {}", f);
        LOG.info("recipe check: {} read, {} failed", read, failed.size());
        server.halt(false);
    }
}
