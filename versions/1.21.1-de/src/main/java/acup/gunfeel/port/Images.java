package acup.gunfeel.port;

import com.mojang.blaze3d.platform.NativeImage;

// 1.21.1 only (delta's part; the old port's Mc.allocated). 26.2's !NativeImage.isClosed(): 1.21.1 frees an image by
// zeroing its pixels pointer, read here (NeoForge 1.21.1 runs with Mojang's names). Client only: NativeImage is the
// client's.
public final class Images {
    private static final java.lang.reflect.Field PIXELS;

    static {
        java.lang.reflect.Field f = null;
        try {
            f = NativeImage.class.getDeclaredField("pixels");
            f.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(Images.class).warn("NativeImage.pixels cannot be read: every image is taken as open", e);
        }
        PIXELS = f;
    }

    private Images() {}

    public static boolean open(NativeImage image) {
        try {
            return PIXELS == null || PIXELS.getLong(image) != 0;
        } catch (IllegalAccessException e) {
            return true;
        }
    }
}
