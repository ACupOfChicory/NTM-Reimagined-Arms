package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.MappedRegistry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/**
 * The items of a system that is off, in a saved inventory: read by the game's own codec and written again as they were,
 * with the registries as the game has them when none of the systems made its items. In a loader that has no class of
 * NTM's: what the real items call there may be what is missing.
 */
class StandInsTest {
    static final Path RES = Path.of("src/main/resources");

    // as the real items saved them
    static final List<String> SAVED = List.of(
            "{\"id\":\"ntmgunfeel:gl54_mag\",\"count\":3,\"components\":{\"ntmgunfeel:gl54_mag\":[\"airburst\",\"he\",\"he\",\"smoke\"]}}",
            "{\"id\":\"ntmgunfeel:gl54_mag_empty\",\"count\":4}",
            "{\"id\":\"ntmgunfeel:gun_gl54\",\"count\":1,\"components\":{\"minecraft:custom_name\":\"mine\",\"ntmgunfeel:gl54_gun\":{\"mag\":[\"he\",\"inc\"],"
                    + "\"chamber\":\"he\",\"want\":[\"he\"],\"inserted\":true},\"ntmgunfeel:gl54_offset\":2,\"ntmgunfeel:gl54_range\":41.5,"
                    + "\"ntmgunfeel:gl54_target\":[1.5,64.0,-3.25]}}",
            "{\"id\":\"ntmgunfeel:gl54_grenade_mustard\",\"count\":64}",
            "{\"id\":\"ntmgunfeel:ammo_g12_shock\",\"count\":64}",
            "{\"id\":\"ntmgunfeel:ammo_g12_rubber_slug\",\"count\":12}",
            "{\"id\":\"ntmgunfeel:ammo_r556_duplex\",\"count\":64}",
            "{\"id\":\"ntmgunfeel:ammo_r762_duplex\",\"count\":64}",
            "{\"id\":\"ntmgunfeel:ammo_bmg50_nuclear\",\"count\":5}",
            "{\"id\":\"hbm:part_mechanism_tc_alloy\",\"count\":7}");

    @Test
    void aSavedStackComesBackAsItWas() throws Exception {
        List<URL> path = new ArrayList<>();
        for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) path.add(new File(p).toURI().toURL());
        Thread t = Thread.currentThread();
        ClassLoader was = t.getContextClassLoader();
        try (var loader = new URLClassLoader(path.toArray(URL[]::new), ClassLoader.getPlatformClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("com.hbm.")) throw new ClassNotFoundException("a stand-in asked for NTM's " + name);
                return super.loadClass(name, resolve);
            }
        }) {
            t.setContextClassLoader(loader);
            var m = Class.forName(Game.class.getName(), true, loader).getDeclaredMethod("saved", List.class);
            m.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, String> got = (Map<String, String>) m.invoke(null, SAVED);
            for (String s : SAVED) assertEquals(JsonParser.parseString(s), JsonParser.parseString(got.get(s)), "saved again");
            assertEquals("true", got.get("lost without them"));
            assertEquals("[mixed, he, empty]", got.get("names").replaceAll("item\\.ntmgunfeel\\.gl54_kind\\.", ""));
        } finally {
            t.setContextClassLoader(was);
        }
    }

    // every item model of the mod's and every item it adds to NTM's parts is in the list, by its name
    @Test
    void theListIsEveryItemOfTheMods() throws IOException {
        TreeSet<String> drawn = new TreeSet<>();
        for (String ns : List.of("ntmgunfeel", "hbm")) try (Stream<Path> files = Files.list(RES.resolve("assets/" + ns + "/items"))) {
            files.map(f -> f.getFileName().toString().replace(".json", "")).filter(n -> !n.endsWith("_off")).forEach(n -> drawn.add(ns + ":" + n));
        }
        TreeSet<String> listed = new TreeSet<>();
        for (OwnItems.Own o : OwnItems.ALL) assertTrue(listed.add(o.id()), o.id() + " twice");
        assertEquals(drawn, listed);
    }

    // a stand-in is not to be made: every recipe that gives one of the mod's own loads with its system only
    @Test
    void nothingIsSpentOnAStandIn() throws IOException {
        Map<String, Feature> own = new TreeMap<>();
        for (OwnItems.Own o : OwnItems.ALL) if (o.id().startsWith("ntmgunfeel:")) own.put(o.id(), o.feature());
        TreeSet<String> made = new TreeSet<>();
        try (Stream<Path> files = Files.walk(RES.resolve("data"))) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().contains("/recipe/") && p.toString().endsWith(".json"))::iterator) {
                JsonObject r = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                for (String key : List.of("result", "output_items", "results", "output")) {
                    JsonElement out = r.get(key);
                    if (out == null) continue;
                    JsonArray all = out.isJsonArray() ? out.getAsJsonArray() : new JsonArray();
                    if (!out.isJsonArray()) all.add(out);
                    for (JsonElement e : all) {
                        String id = e.isJsonObject() && e.getAsJsonObject().has("id") ? e.getAsJsonObject().get("id").getAsString() : "";
                        Feature system = own.get(id);
                        if (system == null) continue;
                        made.add(id);
                        assertTrue(r.has("neoforge:conditions") && r.getAsJsonArray("neoforge:conditions").asList().stream().anyMatch(c ->
                                c.getAsJsonObject().get("type").getAsString().equals("ntmgunfeel:system")
                                        && SystemCondition.CODEC.codec().parse(JsonOps.INSTANCE, c).getOrThrow().system() == system), f + " makes " + id);
                    }
                }
            }
        }
        TreeSet<String> want = new TreeSet<>(own.keySet());
        want.remove("ntmgunfeel:universal_ammo_bag"); // creative only
        assertEquals(want, made, "the mod's items with a recipe");
    }

    /** Runs in the test's loader: the game's registries, its own copy. */
    static final class Game {
        // Bootstrap needs a production flag and an empty mod list
        private static void loader() throws Exception {
            Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
            Object loader = ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
            Field list = type.getDeclaredField("loadingModList"), production = type.getDeclaredField("production"), current = type.getDeclaredField("current");
            for (Field f : List.of(list, production, current)) f.setAccessible(true);
            production.setBoolean(loader, true);
            list.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
            @SuppressWarnings("unchecked")
            AtomicReference<Object> now = (AtomicReference<Object>) current.get(null);
            now.set(loader);
        }

        static Map<String, String> saved(List<String> stacks) throws Exception {
            loader();
            net.minecraft.SharedConstants.tryDetectVersion();
            net.minecraft.server.Bootstrap.bootStrap();
            Map<String, String> out = new TreeMap<>();
            out.put("lost without them", Boolean.toString(stacks.stream().allMatch(s -> read(s) == null)));
            ((MappedRegistry<?>) BuiltInRegistries.DATA_COMPONENT_TYPE).unfreeze(true);
            ((MappedRegistry<?>) BuiltInRegistries.ITEM).unfreeze(true);
            StandIns.components(BuiltInRegistries.DATA_COMPONENT_TYPE);
            StandIns.items(BuiltInRegistries.ITEM);
            BuiltInRegistries.DATA_COMPONENT_TYPE.freeze();
            BuiltInRegistries.ITEM.freeze();
            // the default components, as a loaded world binds them
            BuiltInRegistries.ITEM.listElements().forEach(h -> { if (!h.areComponentsBound()) h.bindComponents(DataComponentMap.EMPTY); });
            for (String s : stacks) {
                ItemStack stack = read(s);
                if (stack != null) out.put(s, ItemStack.CODEC.encodeStart(ops(), stack).getOrThrow().toString());
            }
            List<String> names = new ArrayList<>();
            for (String s : List.of(stacks.get(0), "{\"id\":\"ntmgunfeel:gl54_mag\",\"count\":1,\"components\":{\"ntmgunfeel:gl54_mag\":[\"he\"]}}", stacks.get(1))) {
                var name = (net.minecraft.network.chat.contents.TranslatableContents) read(s).getItem().getName(read(s)).getContents();
                names.add(((net.minecraft.network.chat.contents.TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0]).getContents()).getKey());
            }
            out.put("names", names.toString());
            return out;
        }

        private static RegistryOps<JsonElement> ops() {
            return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).createSerializationContext(JsonOps.INSTANCE);
        }

        private static ItemStack read(String s) {
            return ItemStack.CODEC.parse(ops(), JsonParser.parseString(s)).result().orElse(null);
        }
    }
}
