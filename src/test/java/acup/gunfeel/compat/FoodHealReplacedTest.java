package acup.gunfeel.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.llamalad7.mixinextras.MixinExtrasBootstrap;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;

/**
 * The hunger's healing at a mustard dose with another mod's method in place of the whole FoodData.tick (its mixin at the
 * same priority): Mixin puts all in as in the game, and the game's FoodData and LivingEntity it makes are run. To look for
 * the heal inside that method, as the mod did, ends the game.
 */
class FoodHealReplacedTest {
    private static final String CONFIG = "ntmgunfeel.mixins.json", FOOD = "net.minecraft.world.food.FoodData", LIVING = "net.minecraft.world.entity.LivingEntity";
    private static final String THEIRS = "acup/gunfeel/gas/foodheal/";

    @Test
    void theHungerHealsNothingAtADose() throws Exception {
        JsonObject ours = JsonParser.parseString(Files.readString(CompatTest.RES.resolve(CONFIG))).getAsJsonObject();
        List<String> of = List.of("MixinGasFoodHeal", "MixinGasHeal");
        assertTrue(CompatTest.listed(CONFIG).containsAll(of));
        ours.remove("client");
        ours.add("mixins", list(of));
        assertEquals(List.of(
                "clean: 11.0", // the mod's method heals
                "at a dose: 10.0", "at once after it: 12.0", // a stimpak, a potion
                "broken off: 10.0", "at once after that: 12.0",
                "an empty bar: 11.0"), // what the hurt of hunger sets off
                game(ours, "FoodReplaced"));
    }

    @Test
    void lookedForInsideItEndsTheGame() throws Exception {
        List<String> said = game(config(List.of("HealSought")), "FoodReplaced");
        assertEquals(1, said.size(), said.toString());
        assertTrue(said.getFirst().contains("cannot inject into") && said.getFirst().contains("FoodReplaced with priority 1000"), said.toString());
    }

    private static JsonArray list(List<String> of) {
        JsonArray a = new JsonArray();
        of.forEach(a::add);
        return a;
    }

    private static JsonObject config(List<String> of) {
        JsonObject c = new JsonObject();
        c.addProperty("required", true);
        c.addProperty("package", THEIRS.substring(0, THEIRS.length() - 1).replace('/', '.'));
        c.addProperty("compatibilityLevel", "JAVA_21");
        c.add("mixins", list(of));
        return c;
    }

    @SuppressWarnings("unchecked")
    private static List<String> game(JsonObject ours, String theirs) throws Exception {
        Thread t = Thread.currentThread();
        ClassLoader old = t.getContextClassLoader();
        System.setProperty("mixin.service", ForeignMixinsTest.Service.class.getName());
        System.setProperty("mixin.bootstrapService", ForeignMixinsTest.Boot.class.getName());
        try (Loader loader = new Loader(Map.of("theirs.mixins.json", config(List.of(theirs)).toString()))) {
            t.setContextClassLoader(loader);
            var m = Class.forName(Game.class.getName(), true, loader).getDeclaredMethod("run", String.class, Map.class);
            m.setAccessible(true);
            return (List<String>) m.invoke(null, ours.toString(), loader.made);
        } finally {
            t.setContextClassLoader(old);
            System.clearProperty("mixin.service");
            System.clearProperty("mixin.bootstrapService");
        }
    }

    /** The game and the mod of its own, the two classes with the mixins in. */
    static final class Loader extends URLClassLoader {
        final Map<String, byte[]> made = new HashMap<>();
        private final Map<String, String> files;

        Loader(Map<String, String> files) throws IOException {
            super(path(), ClassLoader.getPlatformClassLoader());
            this.files = files;
        }

        private static URL[] path() throws IOException {
            List<URL> out = new ArrayList<>();
            for (String p : System.getProperty("java.class.path").split(File.pathSeparator)) out.add(new File(p).toURI().toURL());
            return out.toArray(URL[]::new);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] b = made.get(name);
            return b == null ? super.findClass(name) : defineClass(name, b, 0, b.length);
        }

        @Override
        public InputStream getResourceAsStream(String name) {
            String file = files.get(name);
            return file == null ? super.getResourceAsStream(name) : new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Runs in that loader. */
    static final class Game {
        // made: the classes that loader has of us and not from the jars
        static List<String> run(String config, Map<String, byte[]> made) throws Exception {
            MixinBootstrap.init();
            MixinExtrasBootstrap.init();
            ForeignMixinsTest.Game.config = config;
            Mixins.addConfiguration(CONFIG);
            Mixins.addConfiguration("theirs.mixins.json");
            var phase = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
            phase.setAccessible(true);
            phase.invoke(null, MixinEnvironment.Phase.INIT);
            phase.invoke(null, MixinEnvironment.Phase.DEFAULT);
            for (String c : List.of(FOOD, LIVING)) try {
                made.put(c, ForeignMixinsTest.Game.mixin.transformClassBytes(c, c, read(c)));
            } catch (Throwable e) {
                Throwable why = e;
                while (why.getCause() != null) why = why.getCause();
                return List.of(why.toString());
            }
            // the dose is the test's to say (GasServerBaseTest has it from the state), and there are no mods to hear of a heal
            made.put("acup.gunfeel.gas.GasServer", with("acup.gunfeel.gas.GasServer", "noRegen", m -> {
                m.visitFieldInsn(Opcodes.GETSTATIC, Play.class.getName().replace('.', '/'), "dose", "Z");
                m.visitInsn(Opcodes.IRETURN);
            }));
            made.put("net.neoforged.neoforge.event.EventHooks", with("net.neoforged.neoforge.event.EventHooks", "onLivingHeal", m -> {
                m.visitVarInsn(Opcodes.FLOAD, 1);
                m.visitInsn(Opcodes.FRETURN);
            }));
            return Play.heals();
        }

        private static byte[] read(String cls) throws IOException {
            try (InputStream in = Game.class.getClassLoader().getResourceAsStream(cls.replace('.', '/') + ".class")) {
                return in.readAllBytes();
            }
        }

        // the class with that method of another body
        private static byte[] with(String cls, String method, Consumer<MethodNode> body) throws IOException {
            ClassNode n = ForeignMixinsTest.node(read(cls), 0);
            MethodNode m = n.methods.stream().filter(x -> x.name.equals(method)).findFirst().orElseThrow();
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            m.localVariables = null;
            body.accept(m);
            ClassWriter w = new ClassWriter(0);
            n.accept(w);
            return w.toByteArray();
        }
    }

    /**
     * The hunger after that. Apart from {@link Game}: a class that names the player has the JVM load the game's living
     * before Mixin is through with it.
     */
    public static final class Play {
        public static boolean dose;
        private static sun.misc.Unsafe unsafe;

        static List<String> heals() throws Exception {
            bootstrap();
            List<String> out = new ArrayList<>();
            Someone fed = someone(20);
            fed.food.tick(fed);
            out.add("clean: " + fed.hp);
            dose = true;
            fed = someone(20);
            fed.food.tick(fed);
            out.add("at a dose: " + fed.hp);
            fed.heal(2F);
            out.add("at once after it: " + fed.hp);
            fed = someone(20);
            fed.breaks = true;
            try {
                fed.food.tick(fed);
                out.add("not broken off");
            } catch (IllegalStateException e) {
                out.add("broken off: " + fed.hp);
            }
            fed.heal(2F);
            out.add("at once after that: " + fed.hp);
            fed = someone(0);
            fed.food.tick(fed);
            out.add("an empty bar: " + fed.hp);
            return out;
        }

        private static Someone someone(int food) throws Exception {
            Someone p = (Someone) unsafe.allocateInstance(Someone.class);
            p.hp = 10F;
            p.food = new FoodData();
            p.food.setFoodLevel(food);
            return p;
        }

        // the game's registries without a game: a loader in production with no mods (as FlamerBurnTest)
        private static void bootstrap() throws Exception {
            Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            u.setAccessible(true);
            unsafe = (sun.misc.Unsafe) u.get(null);
            Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
            Field f = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
            for (Field x : new Field[] {f, production, mods}) x.setAccessible(true);
            @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) f.get(null);
            Object loader = unsafe.allocateInstance(type);
            production.setBoolean(loader, true);
            mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
            current.set(loader);
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        }
    }

    /** A player of no world: its health and its hunger. */
    static final class Someone extends ServerPlayer {
        float hp;
        FoodData food;
        boolean breaks;

        private Someone() {
            super(null, null, null, null);
        }

        @Override
        public float getHealth() {
            return hp;
        }

        @Override
        public void setHealth(float hp) {
            this.hp = hp;
        }

        @Override
        public FoodData getFoodData() {
            return food;
        }

        // the mod's method breaks off when it is so (FoodReplaced)
        @Override
        public boolean isSpectator() {
            return breaks;
        }
    }
}
