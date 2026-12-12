package acup.gunfeel.gl54;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.ToIntFunction;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import acup.gunfeel.GunFeel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

// 1.21.1's only (26.2 tints the layers by items/*.json's tint sources): the build turns those sources into a table
// (assets/ntmgunfeel/item_tints_1211.json: item -> the source of each tint index, null for none) and the item models into
// 1.21.1's layered ones; here each tinted item gets an ItemColor that asks the same MagTint and GrenadeTint. Client only.
public final class Gl54Tints {
    static final String TABLE = "/assets/ntmgunfeel/item_tints_1211.json";

    private Gl54Tints() {
    }

    public static void register(RegisterColorHandlersEvent.Item e) {
        JsonObject table;
        try (InputStream in = Gl54Tints.class.getResourceAsStream(TABLE)) {
            if (in == null) {
                GunFeel.LOGGER.warn("GL-54: no {}, its items stay untinted", TABLE);
                return;
            }
            table = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException ex) {
            GunFeel.LOGGER.warn("GL-54: {} unreadable, its items stay untinted", TABLE, ex);
            return;
        }
        for (var entry : table.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ntmgunfeel", entry.getKey()));
            if (item == Items.AIR) continue;
            JsonArray layers = entry.getValue().getAsJsonArray();
            @SuppressWarnings("unchecked")
            ToIntFunction<ItemStack>[] byIndex = new ToIntFunction[layers.size()];
            for (int i = 0; i < byIndex.length; i++) byIndex[i] = source(layers.get(i), entry.getKey());
            e.register((stack, index) -> index >= 0 && index < byIndex.length && byIndex[index] != null
                    ? byIndex[index].applyAsInt(stack) : -1, item);
        }
    }

    // a tint source of items/*.json as the table has it; 26.2's constant is an RGB made opaque
    private static ToIntFunction<ItemStack> source(JsonElement j, String item) {
        if (j == null || j.isJsonNull()) return null;
        JsonObject o = j.getAsJsonObject();
        String type = o.get("type").getAsString();
        switch (type) {
            case "minecraft:constant": {
                int argb = 0xFF000000 | o.get("value").getAsInt();
                return s -> argb;
            }
            case "ntmgunfeel:grenade_tint": {
                GrenadeTint t = new GrenadeTint(o.get("kind").getAsString());
                return s -> t.calculate(s, null, null);
            }
            case "ntmgunfeel:mag_tint": {
                MagTint t = new MagTint(o.get("index").getAsInt());
                return s -> t.calculate(s, null, null);
            }
            default:
                GunFeel.LOGGER.warn("GL-54: {} has a tint of an unknown type {}, left untinted", item, type);
                return null;
        }
    }
}
