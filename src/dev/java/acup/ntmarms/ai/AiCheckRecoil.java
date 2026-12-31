package acup.ntmarms.ai;

import acup.ntmarms.NtmApi;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import com.hbm.interfaces.injected.GunWielder;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The AI's recoil table: every NTM gun's recoil lambda (its first receiver's), as NTM runs it on the shooting player's
 * client, run here on the client's thread for a player who is not in the world, {@value #SAMPLES} times each from a seed
 * of the gun's own; the means and spreads go in a table. It must be the one the jar ships (AiRecoil.TABLE): when NTM
 * changes its recoil the check fails, and the fresh table is next to the result file to copy in. In the client's check
 * (ClientSmoke), not the AI's: NTM NEXT's recoil asks for the client's player, a class a dedicated server cannot load.
 */
public final class AiCheckRecoil {
    static final int SAMPLES = 2000;

    private AiCheckRecoil() {
    }

    public static void run(ClientLevel level, Path fresh, BiConsumer<Boolean, String> check) {
        Map<String, AiRecoil.Kick> sampled = new TreeMap<>();
        List<String> failed = new ArrayList<>();
        int none;
        try {
            none = sample(level, sampled, failed);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        List<String> lines = new ArrayList<>();
        lines.add("# Each NTM gun's recoil per shot, NTM's units, sampled from its recoil lambda by the AI check (AiCheckRecoil):");
        lines.add("# gun, up, its spread, aside, its spread, the share of a kick NTM lets linger a tick, the share of the view back a tick");
        sampled.forEach((gun, k) -> lines.add(k.tsv(gun)));
        try {
            Files.createDirectories(fresh.getParent());
            Files.write(fresh, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            check.accept(false, "the fresh recoil table is written");
        }
        Map<String, AiRecoil.Kick> shipped = AiRecoil.table();
        boolean same = shipped.size() == sampled.size();
        for (var e : sampled.entrySet()) {
            AiRecoil.Kick s = shipped.get(e.getKey());
            same &= s != null && s.tsv(e.getKey()).equals(e.getValue().tsv(e.getKey()));
        }
        StringBuilder some = new StringBuilder();
        for (String gun : List.of("hbm:gun_carbine", "hbm:gun_g3", "hbm:gun_heavy_revolver", "hbm:gun_am180")) {
            AiRecoil.Kick k = sampled.get(gun);
            if (k != null) some.append(String.format(java.util.Locale.ROOT, " %s up %.2f±%.2f aside %.2f±%.2f back %.2f a tick;", gun.substring(4), k.up(),
                    k.upSpread(), k.side(), k.sideSpread(), k.rebound()));
        }
        acup.ntmarms.NtmArms.LOGGER.info("[clientcheck] recoil: " + sampled.size() + " NTM guns kick, " + none + " do not" + (failed.isEmpty() ? "" : ", lambdas that failed here: " + failed)
                + ";" + some);
        check.accept(same && failed.isEmpty(), "the jar's AI recoil table is NTM's recoil now (else copy " + fresh.getFileName() + " into src/main/resources): "
                + sampled.size() + " guns kick, " + none + " do not, " + failed.size() + " failed");
    }

    // NTM's: the kick up, aside, the share that lingers, the share of the view back
    private static final List<Field> FIELDS = Stream.of("vertical", "horizontal", "decay", "rebound").map(AiCheckRecoil::field).toList();

    private static Field field(String name) {
        try {
            Field f = GunBaseNTItem.Recoil.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    // whoever shoots, NTM gives the kick to the client's own player
    private static GunBaseNTItem.Recoil recoil() {
        return ((GunWielder) Minecraft.getInstance().player).hbm$gunRecoil();
    }

    private static float[] kick() throws IllegalAccessException {
        float[] now = new float[FIELDS.size()];
        for (int i = 0; i < now.length; i++) now[i] = FIELDS.get(i).getFloat(recoil());
        return now;
    }

    private static void kick(float... to) throws IllegalAccessException {
        for (int i = 0; i < to.length; i++) FIELDS.get(i).setFloat(recoil(), to[i]);
    }

    /** every gun's kicks into out; the guns that give none */
    private static int sample(ClientLevel level, Map<String, AiRecoil.Kick> out, List<String> failed) throws IllegalAccessException {
        RemotePlayer p = new RemotePlayer(level, new GameProfile(UUID.fromString("6a1b2c3d-0000-4000-8000-b2b2b2b2b2b2"), "armsai_recoil"));
        float[] before = kick();
        int none = 0;
        try {
            for (Item item : BuiltInRegistries.ITEM) {
                if (!(item instanceof GunBaseNTItem gun)) continue;
                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                ItemStack stack = new ItemStack(item);
                try {
                    GunConfig cfg = gun.getConfig(stack, 0);
                    Receiver[] recs = NtmApi.receivers(cfg, stack);
                    BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> recoil = recs == null || recs.length == 0 ? null : recs[0].getRecoil(stack);
                    if (recoil == null) {
                        none++;
                        continue;
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    GunBaseNTItem.LambdaContext ctx = new GunBaseNTItem.LambdaContext(cfg, p, p.getInventory(), 0);
                    p.getRandom().setSeed(id.hashCode());
                    double up = 0, upSq = 0, side = 0, sideSq = 0;
                    float decay = 0.75F, rebound = 0.25F;
                    for (int i = 0; i < SAMPLES; i++) {
                        kick(0F, 0F);
                        recoil.accept(stack, ctx);
                        float[] k = kick();
                        double v = k[0], h = k[1];
                        up += v;
                        upSq += v * v;
                        side += h;
                        sideSq += h * h;
                        decay = k[2];
                        rebound = k[3];
                    }
                    up /= SAMPLES;
                    side /= SAMPLES;
                    float upSd = (float) Math.sqrt(Math.max(0, upSq / SAMPLES - up * up)), sideSd = (float) Math.sqrt(Math.max(0, sideSq / SAMPLES - side * side));
                    if (up == 0 && side == 0 && upSd == 0 && sideSd == 0) {
                        none++;
                        continue;
                    }
                    out.put(id, new AiRecoil.Kick((float) up, upSd, (float) side, sideSd, decay, rebound));
                } catch (Exception | LinkageError t) {
                    failed.add(id + " (" + t.getClass().getSimpleName() + ")");
                }
            }
        } finally {
            kick(before);
        }
        return none;
    }
}
