package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GlyphidPartsTest {
    // as the profiles have them (ntmgunfeel-heads.json: mesh/root/parts/12/base is the jaw, the head)
    @Test
    void namesAsTheProfilesHaveThem() {
        assertEquals("root/parts/0/base", GlyphidParts.name("root/base/0"));
        assertEquals("root/parts/12/base", GlyphidParts.name("root/base/12"));
        assertEquals("root/miniNuke/base", GlyphidParts.name("root/base/27"));
        assertEquals("root/parts/12/overlay", GlyphidParts.name("root/layers/12"));
        // the visual of before, and any other mob's
        assertEquals("root/parts/12/base", GlyphidParts.name("root/parts/12/base"));
        assertEquals("root/tree/head", GlyphidParts.name("root/tree/head"));
    }
}
