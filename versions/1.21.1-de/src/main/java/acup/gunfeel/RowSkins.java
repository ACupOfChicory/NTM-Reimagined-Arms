package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public final class RowSkins {
    private static final int FIRST = 1 << 24;
    private static final List<ResourceLocation> TEXTURES = new ArrayList<>();

    private RowSkins() {
    }

    private static final Map<String, ResourceLocation> PICTURES = new ConcurrentHashMap<>();

    public static @Nullable ResourceLocation of(ItemStack stack) {
        StackRows.Mark mark = stack.get(StackRows.MARK.get());
        if (mark == null || PICTURES.isEmpty()) return null;
        RowFile.Level level = StackRows.level(stack);
        ResourceLocation own = level == null ? null : PICTURES.get(level.texture());
        return own != null ? own : PICTURES.get(seen(mark.id(), mark.level()));
    }

    private static String seen(String id, int level) {
        return "ntmgunfeel:seen/" + id.toLowerCase(java.util.Locale.ROOT) + "/" + level;
    }

    static void open(byte[] key) {
        if (!RowFile.open(key)) return;
        RowParts.register();
        RowFile.now().pictures().forEach(RowSkins::picture);
    }

    static void show(RowSkinPayload p) {
        picture(seen(p.id(), p.level()), p.png());
    }

    private static void picture(String name, byte[] png) {
        ResourceLocation at = ResourceLocation.tryParse(name);
        if (at == null || PICTURES.containsKey(name)) return;
        try {
            Minecraft.getInstance().getTextureManager().register(at, new DynamicTexture(NativeImage.read(png)));
            PICTURES.put(name, at);
        } catch (java.io.IOException e) {
            GunFeel.LOGGER.warn("A texture was not read", e);
        }
    }

    static void leave() {
        PICTURES.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        PICTURES.clear();
        if (!Minecraft.getInstance().hasSingleplayerServer()) RowFile.close();
    }

    public static int number(ItemStack stack) {
        ResourceLocation own = of(stack);
        if (own == null) return 0;
        synchronized (TEXTURES) {
            int at = TEXTURES.indexOf(own);
            if (at < 0) {
                at = TEXTURES.size();
                TEXTURES.add(own);
            }
            return FIRST + at;
        }
    }

    public static ResourceLocation of(List<Integer> mods, ResourceLocation ntm) {
        for (int id : mods) if (id >= FIRST) synchronized (TEXTURES) {
            return id - FIRST < TEXTURES.size() ? TEXTURES.get(id - FIRST) : ntm;
        }
        return ntm;
    }
}
