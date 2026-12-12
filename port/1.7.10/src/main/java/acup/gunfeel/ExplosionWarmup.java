package acup.gunfeel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

/**
 * The first explosion of each kind in a session made a frame longer: the game's thread loaded the classes it needed
 * then, NTM's (its effect packets, particles, the clouds) and the mod's, and the clouds' textures (26.2:
 * ExplosionWarmup). Here they are loaded beforehand, once, at the first tick of the main menu; the classes not
 * initialized: their static parts run when the game first uses them, as before. On the game's own thread, unlike 26.2:
 * 1.7.10's class loader and the mods' transformers behind it are not made for a second one. The game itself loads the
 * textures anew with the resources. Nothing drawn changes.
 */
final class ExplosionWarmup {
    // NTM's classes of an explosion's effects on the client, by package or class name
    private static final String[] HBM = {"com/hbm/packet/toclient/", "com/hbm/particle/", "com/hbm/entity/effect/",
            "com/hbm/render/entity/effect/", "com/hbm/explosion/vanillant/standard/ExplosionEffect"};
    // the mod's: the crumbs and puffs a blast at machines throws
    private static final List<String> OURS = List.of("acup.gunfeel.BulletFx");
    // the textures NTM's clouds and particles are drawn with
    private static final String[] TEXTURES = {"particle_base", "flare", "explosion", "explosion_bf", "shockwave", "haze", "rbmk_fire", "rbmk_jet_steam"};

    private static boolean done;

    private ExplosionWarmup() {
    }

    /** every client tick: the first one loads them */
    static void tick() {
        if (done) return;
        done = true;
        long t0 = System.nanoTime();
        List<String> names = names();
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
        long t1 = System.nanoTime();
        TextureManager textures = Minecraft.getMinecraft().getTextureManager();
        for (String name : TEXTURES) textures.bindTexture(new ResourceLocation("hbm", "textures/particle/" + name + ".png"));
        GunFeel.LOGGER.info("[warmup] {} of {} classes of explosions' effects loaded in {} ms, {} textures in {} ms", loaded, names.size(),
                (t1 - t0) / 1_000_000, TEXTURES.length, (System.nanoTime() - t1) / 1_000_000);
    }

    private static List<String> names() {
        List<String> names = new ArrayList<>(OURS);
        ModContainer ntm = Loader.instance().getIndexedModList().get("hbm");
        // (a folder of classes in NTM's own dev run: nothing to warm there)
        if (ntm == null || ntm.getSource() == null || !ntm.getSource().isFile()) return names;
        try (JarFile jar = new JarFile(ntm.getSource())) {
            for (ZipEntry e : Collections.list(jar.entries())) {
                String name = e.getName();
                if (!name.endsWith(".class")) continue;
                for (String p : HBM)
                    if (name.startsWith(p)) {
                        names.add(name.substring(0, name.length() - 6).replace('/', '.'));
                        break;
                    }
            }
        } catch (IOException ex) {
            GunFeel.LOGGER.warn("[warmup] NTM's jar cannot be read", ex);
        }
        return names;
    }
}
