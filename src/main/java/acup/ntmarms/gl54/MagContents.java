package acup.ntmarms.gl54;

import java.util.List;

import com.mojang.serialization.Codec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

// What a 20 mm magazine of old held (OldMagazine): the keys of its grenades (GrenadeKind.key), at most 8, as worlds have it saved.
public record MagContents(List<String> rounds) {
    private static final int MOST = 8;
    public static final Codec<MagContents> CODEC = Codec.STRING.listOf(0, MOST).xmap(MagContents::new, MagContents::rounds);
    public static final StreamCodec<RegistryFriendlyByteBuf, MagContents> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(MOST)).map(MagContents::new, MagContents::rounds).cast();

    public MagContents {
        rounds = List.copyOf(rounds);
    }

    /** the grenades of so many magazines of these contents, by kind in the order they stood */
    public java.util.Map<String, Integer> grenades(int magazines) {
        var out = new java.util.LinkedHashMap<String, Integer>();
        for (String kind : rounds) out.merge(kind, magazines, Integer::sum);
        return out;
    }
}
