package acup.gunfeel;

/** A texture's opaque pixels, as sums over the rectangle up to each (26.2's ModelTextureMask loads the texture). */
public record MaskAlpha(int width, int height, int[] sums) {
    public boolean pixel(float u,float v) {
        int x=Math.clamp((int)Math.floor(u*width),0,width-1), y=Math.clamp((int)Math.floor(v*height),0,height-1);
        int stride=width+1;
        return sums[(y+1)*stride+x+1]-sums[y*stride+x+1]-sums[(y+1)*stride+x]+sums[y*stride+x]>0;
    }
    public boolean any(float u0, float v0, float u1, float v1) {
        int x0 = Math.clamp((int) Math.floor(u0 * width + 1e-4), 0, width);
        int y0 = Math.clamp((int) Math.floor(v0 * height + 1e-4), 0, height);
        int x1 = Math.clamp((int) Math.ceil(u1 * width - 1e-4), 0, width);
        int y1 = Math.clamp((int) Math.ceil(v1 * height - 1e-4), 0, height);
        int stride = width + 1;
        return x1 > x0 && y1 > y0 && sums[y1 * stride + x1] - sums[y0 * stride + x1]
                - sums[y1 * stride + x0] + sums[y0 * stride + x0] > 0;
    }

    public static MaskAlpha alpha(int width, int height, int[] argb) {
        int stride = width + 1;
        int[] sums = new int[stride * (height + 1)];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++)
            sums[(y + 1) * stride + x + 1] = ((argb[y * width + x] >>> 24) != 0 ? 1 : 0)
                    + sums[y * stride + x + 1] + sums[(y + 1) * stride + x] - sums[y * stride + x];
        return new MaskAlpha(width, height, sums);
    }

    // Трещины голема или ошейник лежат на уже видимой поверхности тела и формы
    // не добавляют. Поля шляпы жителя, прозрачные в основе, остаются.
    // Без маски основа закрывает весь куб, а слой без маски — непрозрачен.
    public static MaskAlpha difference(MaskAlpha overlay, MaskAlpha base) {
        if (base == null) return alpha(1, 1, new int[1]);
        var size = overlay == null ? base : overlay;
        int width = size.width(), height = size.height();
        int[] argb = new int[width * height];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            float u = (x + .5F) / width, v = (y + .5F) / height;
            if ((overlay == null || overlay.pixel(u, v)) && !base.pixel(u, v)) argb[y * width + x] = 0xFF000000;
        }
        return alpha(width, height, argb);
    }
}
