package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

// The first explosion of each kind in a session made a frame 9-17 ms longer (the perf review's finding 4): the render
// thread loaded the classes it needed then, NTM's (its effect payloads, particles, the Fat Man's cloud, its sound
// occlusion) and the mod's (BulletFx), and the Fat Man's cloud loaded its textures (charlie-267: the long frames'
// stacks). Here they are loaded beforehand: the classes at the client's setup, on a thread of their own and not
// initialized (their static parts run when the game first uses them, as before); the textures with the resources,
// on every reload. Nothing drawn changes.
final class ExplosionWarmup {
    // NTM's classes of an explosion's effects on the client, by package or class name
    private static final List<String> HBM = List.of("com.hbm.packet.layout.", "com.hbm.client.effect.", "com.hbm.particle.", "com.hbm.client.particle.",
            "com.hbm.entity.effect.", "com.hbm.client.ClientEffects", "com.hbm.client.TorexClientFX", "com.hbm.client.compat.SoundPhysicsOcclusion");
    // the mod's: the crumbs and puffs a blast at machines throws
    private static final List<String> OURS = List.of("acup.gunfeel.BulletFx");
    // the textures NTM's effect visuals draw with (TorexVisual, EffectVisuals, the particles')
    private static final List<Identifier> TEXTURES = List.of(
            hbm("particle_base"), hbm("flare"), hbm("explosion"), hbm("explosion_bf"), hbm("shockwave"), hbm("haze"),
            hbm("dead_leaf"), hbm("rbmk_fire"), hbm("rbmk_jet_steam"),
            Identifier.fromNamespaceAndPath("flywheel", "textures/flywheel/white.png"));

    private ExplosionWarmup() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(FMLClientSetupEvent.class, e -> {
            Thread t = new Thread(ExplosionWarmup::classes, "ntmgunfeel-explosion-warmup");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        });
        modBus.addListener(AddClientReloadListenersEvent.class, e -> e.addListener(Identifier.fromNamespaceAndPath("ntmgunfeel", "explosion_warmup"),
                (ResourceManagerReloadListener) manager -> textures()));
    }

    private static void classes() {
        long t0 = System.nanoTime();
        List<String> names = new ArrayList<>(OURS);
        var ntm = ModList.get().getModFileById("hbm");
        if (ntm != null) ntm.getFile().getScanResult().getClasses().forEach(c -> {
            String name = c.clazz().getClassName();
            for (String p : HBM)
                if (name.startsWith(p)) {
                    names.add(name);
                    break;
                }
        });
        ClassLoader loader = ExplosionWarmup.class.getClassLoader();
        int loaded = 0;
        for (String name : names) {
            try {
                Class.forName(name, false, loader);
                loaded++;
            } catch (Throwable x) {
                // a class this side cannot load (a server's, a missing compat mod's): the game would not load it either
            }
        }
        DebugLog.LOGGER.info("[warmup] {} of {} classes of explosions' effects loaded in {} ms", loaded, names.size(), (System.nanoTime() - t0) / 1_000_000);
    }

    private static void textures() {
        var textures = Minecraft.getInstance().getTextureManager();
        for (Identifier id : TEXTURES) textures.getTexture(id);
    }

    private static Identifier hbm(String particle) {
        return Identifier.fromNamespaceAndPath("hbm", "textures/particle/" + particle + ".png");
    }
}
