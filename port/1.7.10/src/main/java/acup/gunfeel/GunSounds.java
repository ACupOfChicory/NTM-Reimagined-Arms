package acup.gunfeel;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S29PacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/**
 * The mod's own sounds (assets/ntmgunfeel/sounds.json) on 1.7.10, whose game takes neither a file's
 * attenuation_distance nor a category at the place of playing: every sound fades over 16 blocks, and one with no category
 * in the file goes by the master slider alone. Any sound of the mod's, however it was started, is heard as far as the
 * file says and by its slider (MixinSoundManager, {@link GunSound}); here how far that is, and a sound from the server.
 */
public final class GunSounds {
    public static final String DOMAIN = "ntmgunfeel";
    /** the game's own distance, blocks: a sound with none in the file */
    public static final float DISTANCE = 16F;

    private static volatile Map<String, Float> distances;

    private GunSounds() {
    }

    /** blocks over which the mod's sound fades to nothing: {@code name} without the domain ("bullet.whizz") */
    public static float distance(String name) {
        Map<String, Float> d = distances;
        if (d == null) distances = d = load();
        return d.getOrDefault(name, DISTANCE);
    }

    private static Map<String, Float> load() {
        try (InputStream in = GunSounds.class.getResourceAsStream("/assets/" + DOMAIN + "/sounds.json")) {
            if (in == null) return Map.of();
            return read(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            GunFeel.LOGGER.warn("Could not read sounds.json; the mod's sounds fade over {} blocks", DISTANCE, e);
            return Map.of();
        }
    }

    // a sound's files all have one distance; the longest, should they ever differ
    static Map<String, Float> read(Reader json) {
        Map<String, Float> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> sound : new JsonParser().parse(json).getAsJsonObject().entrySet()) {
            float far = 0F;
            for (JsonElement file : sound.getValue().getAsJsonObject().getAsJsonArray("sounds")) {
                JsonObject f = file.isJsonObject() ? file.getAsJsonObject() : null;
                far = Math.max(far, f != null && f.has("attenuation_distance") ? f.get("attenuation_distance").getAsFloat() : DISTANCE);
            }
            if (far > 0F) out.put(sound.getKey(), far);
        }
        return out;
    }

    /** the distance at that volume: past 1 it is heard further, not louder (both games) */
    static float reach(float distance, float volume) {
        return distance * Math.max(volume, 1F);
    }

    /**
     * The server: {@code id} ("ntmgunfeel:bullet.whizz", or a sound of the game's or NTM's) to everyone near but
     * {@code except}, as 26.2's Level.playSound with a sound of no range of its own
     */
    public static void play(World world, EntityPlayer except, double x, double y, double z, String id, float volume, float pitch) {
        play(world, except, x, y, z, id, reach(DISTANCE, volume), volume, pitch);
    }

    /** the same, sent to everyone within {@code range} blocks (26.2: a sound of a fixed range) */
    public static void play(World world, EntityPlayer except, double x, double y, double z, String id, double range, float volume, float pitch) {
        if (world.isRemote) return;
        MinecraftServer.getServer().getConfigurationManager().sendToAllNearExcept(except, x, y, z, range, world.provider.dimensionId,
                new S29PacketSoundEffect(id, x, y, z, volume, pitch));
    }
}
