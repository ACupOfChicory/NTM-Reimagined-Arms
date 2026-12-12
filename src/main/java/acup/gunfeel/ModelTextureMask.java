package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.NativeImage;

// Пустые UV-области не являются геометрией попадания. Маски и результат для каждого куба кэшируются.
public final class ModelTextureMask {
    private record Cache(MaskAlpha alpha, Map<ModelPart.Cube, ModelCubeGeometry> cubes) {}
    // Слой поверх той же модели: только пиксели, прозрачные в основной текстуре.
    private record Overlay(Identifier texture, Identifier base) {}
    private static final Map<ModelPart.Cube,ModelCubeGeometry> UNMASKED=new IdentityHashMap<>();
    private static final Map<Object, Cache> TEXTURES = new java.util.HashMap<>();
    private static final Map<Object, Map<ModelPart, List<ModelPart.Cube>>> PARTS = new java.util.HashMap<>();
    private static int generation;
    private static final Map<net.minecraft.client.renderer.rendertype.RenderType,Identifier> RENDER_TEXTURES=new java.util.WeakHashMap<>();

    public static Identifier texture(net.minecraft.client.renderer.rendertype.RenderType type) {
        synchronized(RENDER_TEXTURES) {
            if(RENDER_TEXTURES.containsKey(type)) return RENDER_TEXTURES.get(type);
            Identifier result=null;
            //? if <26 {
            /*// 1.21.1: DE reads a type's texture, its own types' and vanilla's
            if(true) { result=com.hbm.backport.client.rendertype.RenderTypeInfo.texture(type); RENDER_TEXTURES.put(type,result); return result; }
            *///?}
            try {
                var stateField=type.getClass().getDeclaredField("state"); stateField.setAccessible(true);
                Object state=stateField.get(type);
                var textures=state.getClass().getDeclaredField("textures"); textures.setAccessible(true);
                Object binding=((Map<?,?>)textures.get(state)).get("Sampler0");
                if(binding!=null) {
                    var location=binding.getClass().getDeclaredMethod("location"); location.setAccessible(true);
                    result=(Identifier)location.invoke(binding);
                }
            } catch(ReflectiveOperationException ex) {
                org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").debug("Нет текстуры render type {}: {}",type,ex.toString());
            }
            RENDER_TEXTURES.put(type,result); return result;
        }
    }

    private ModelTextureMask() {}

    public static boolean visible(ModelPart.Cube cube, MaskAlpha mask) {
        if (mask == null) return true;
        //? if >=26 {
        for (var face : cube.polygons) {
        //?} else {
        /*for (var face : acup.gunfeel.port.CubeFaces.of(cube)) {
        *///?}
            float u0 = Float.POSITIVE_INFINITY, v0 = u0, u1 = Float.NEGATIVE_INFINITY, v1 = u1;
            for (var vertex : face.vertices()) {
                u0 = Math.min(u0, vertex.u()); v0 = Math.min(v0, vertex.v());
                u1 = Math.max(u1, vertex.u()); v1 = Math.max(v1, vertex.v());
            }
            if (mask.any(u0, v0, u1, v1)) return true;
        }
        return false;
    }

    public static boolean visible(ModelPart.Cube cube, Identifier texture) {
        return geometry(cube,texture).visible();
    }
    private static boolean visibleFor(ModelPart.Cube cube, Object key) {
        return geometryFor(cube,key).visible();
    }

    public static ModelCubeGeometry geometry(ModelPart.Cube cube,Identifier texture) {
        return geometryFor(cube,texture);
    }
    private static ModelCubeGeometry geometryFor(ModelPart.Cube cube,Object key) {
        if(key==null) return UNMASKED.computeIfAbsent(cube,c -> ModelCubes.bake(c,null));
        Cache cache = cache(key);
        return cache.cubes().computeIfAbsent(cube, c -> ModelCubes.bake(c, cache.alpha()));
    }
    public static MaskAlpha mask(Identifier texture) { return texture==null?null:cache(texture).alpha(); }
    private static Cache cache(Object key) {
        var cached = TEXTURES.get(key);
        if (cached != null) return cached;
        // Части разности загружаются до записи: computeIfAbsent не допускает
        // вложенного изменения той же карты.
        var mask = key instanceof Overlay overlay ? MaskAlpha.difference(cache(overlay.texture()).alpha(), cache(overlay.base()).alpha())
                : load((Identifier) key);
        var result = new Cache(mask, new IdentityHashMap<>());
        TEXTURES.put(key, result);
        return result;
    }
    private static MaskAlpha load(Identifier id) {
        MaskAlpha mask = null;
        try {
            var resource=Minecraft.getInstance().getResourceManager().getResource(id);
            if(resource.isPresent()) try(var stream=resource.get().open();var image=NativeImage.read(stream)) {
                //? if >=26 {
                mask=MaskAlpha.alpha(image.getWidth(),image.getHeight(),image.getPixels());
                //?} else {
                /*// 1.21.1's pixels are ABGR: the alpha, all the mask reads, is the top byte as in 26.2's ARGB
                mask=MaskAlpha.alpha(image.getWidth(),image.getHeight(),image.getPixelsRGBA());
                *///?}
            } else if(Minecraft.getInstance().getTextureManager().getTexture(id) instanceof net.minecraft.client.renderer.texture.DynamicTexture dynamic) {
                // Сетевые скины не лежат в ресурс-паке. Изображение принадлежит
                // TextureManager: копируем альфу и не закрываем NativeImage.
                var image=dynamic.getPixels();
                //? if >=26 {
                if(image!=null && !image.isClosed()) mask=MaskAlpha.alpha(image.getWidth(),image.getHeight(),image.getPixels());
                //?} else {
                /*if(image!=null && acup.gunfeel.port.Images.open(image)) mask=MaskAlpha.alpha(image.getWidth(),image.getHeight(),image.getPixelsRGBA());
                *///?}
            }
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").debug("Model texture mask {}: {}", id, ex.toString());
        }
        return mask;
    }

    public static ModelPoseCapture.Parts parts(Identifier texture) { return partsFor(texture); }
    // Повторная отрисовка основной модели с другой текстурой.
    public static ModelPoseCapture.Parts parts(Identifier texture, Identifier base) {
        return base == null || texture == null || base.equals(texture) ? partsFor(texture) : partsFor(new Overlay(texture, base));
    }
    private static ModelPoseCapture.Parts partsFor(Object key) {
        Map<ModelPart, List<ModelPart.Cube>> cache = PARTS.computeIfAbsent(key, k -> new IdentityHashMap<>());
        return new ModelPoseCapture.Parts() {
            public List<ModelPart.Cube> cubes(ModelPart p) {
                return cache.computeIfAbsent(p, part -> ModelPoseCapture.ACCESS.cubes(part).stream().filter(c -> visibleFor(c, key)).toList());
            }
            public Map<String, ModelPart> children(ModelPart p) { return ModelPoseCapture.ACCESS.children(p); }
            public ModelCubeGeometry geometry(ModelPart.Cube cube) { return geometryFor(cube,key); }
        };
    }

    public static int generation() { return generation; }
    public static void clear() { TEXTURES.clear(); PARTS.clear(); UNMASKED.clear(); RENDER_TEXTURES.clear(); generation++; }
}
