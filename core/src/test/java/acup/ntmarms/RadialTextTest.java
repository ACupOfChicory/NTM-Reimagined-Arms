package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.render.GuiCanvas;

// The radial menu's text while the menu opens and closes: 1.21.1's font draws an alpha under 4 of 255 as opaque, so
// such a text is not drawn at all.
class RadialTextTest {
    private static List<Integer> drawn(float open) {
        List<Integer> alphas = new ArrayList<>();
        var f = new RadialLooks.Frame();
        f.open = open;
        f.g = (GuiCanvas) Proxy.newProxyInstance(GuiCanvas.class.getClassLoader(), new Class<?>[] {GuiCanvas.class}, (p, m, a) -> {
            if (m.getName().equals("width")) return 10;
            if (m.getName().equals("text")) alphas.add((Integer) a[3] >>> 24);
            return null;
        });
        RadialLooks.text(f, "9mm", 0, 0, 0xFFFFFF, 1, 1);
        return alphas;
    }

    @Test
    void noTextTheFontWouldDrawOpaque() {
        for (int i = 0; i <= 1000; i++)
            for (int alpha : drawn(i / 1000F)) assertTrue(alpha >= 4, "open " + i / 1000F + ": alpha " + alpha);
    }

    @Test
    void theRestIsDrawnAsBefore() {
        assertEquals(List.of(255), drawn(1));
        assertEquals(List.of(128), drawn(0.5F));
        assertEquals(List.of(4), drawn(4 / 255F));
    }
}
