package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import acup.gunfeel.mixins.early.AbstractTextureAccess;
import acup.gunfeel.mixins.early.TextureManagerAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.util.ResourceLocation;

/**
 * The textures by GL's numbers: 1.7.10's renderers bind one and draw, and what was drawn keeps only the number (26.2: a
 * render type names its texture). And their names as 26.2 has them, which the mod's lists are written in.
 */
final class TextureNames {
    private TextureNames() {
    }

    private static final Map<Integer, ResourceLocation> BY_ID = new HashMap<>();
    // the manager's count of textures at the last look through it: a number not found is not looked for again till then
    private static int seen;

    private static Map<ResourceLocation, Object> all() {
        return ((TextureManagerAccess) Minecraft.getMinecraft().getTextureManager()).gunfeel$textures();
    }

    /** the texture the game holds under this name, not loaded when it has none */
    static @Nullable Object present(ResourceLocation name) {
        return all().get(name);
    }

    // its number as it is: AbstractTexture.getGlTextureId makes one for a texture without
    private static int id(@Nullable Object texture) {
        return texture instanceof AbstractTexture ? ((AbstractTextureAccess) texture).gunfeel$id() : -1;
    }

    /** the name of the texture bound now (the game's thread), null: none of the texture manager's */
    static @Nullable ResourceLocation bound() {
        int id = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (id <= 0) return null;
        Map<ResourceLocation, Object> all = all();
        ResourceLocation name = BY_ID.get(id);
        // a texture loaded anew has another number, and its old one may be another's
        if (name != null && id(all.get(name)) == id) return name;
        if (name == null && all.size() == seen) return null;
        BY_ID.clear();
        seen = all.size();
        for (Map.Entry<ResourceLocation, Object> e : all.entrySet()) {
            int n = id(e.getValue());
            if (n > 0) BY_ID.put(n, e.getKey());
        }
        return BY_ID.get(id);
    }

    static void clear() {
        BY_ID.clear();
        seen = 0;
    }

    /** 26.2's name of a texture: "hbm:textures/models/x.png" is there "hbm:textures/block/models/x.png" */
    static String of26(String domain, String path) {
        if (path.startsWith("textures/models/")) path = "textures/block/models/" + path.substring("textures/models/".length());
        else if (path.startsWith("textures/blocks/")) path = "textures/block/" + path.substring("textures/blocks/".length());
        else if (path.startsWith("textures/items/")) path = "textures/item/" + path.substring("textures/items/".length());
        return domain + ":" + path;
    }

    static String of26(ResourceLocation name) {
        return of26(name.getResourceDomain(), name.getResourcePath());
    }
}
