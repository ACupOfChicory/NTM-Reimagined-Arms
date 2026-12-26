package acup.gunfeel.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiFit;
import acup.gunfeel.ai.AiProfile;
import acup.gunfeel.ai.AiSkill;

// What is kept on a mob made by a group: the same bot after its chunk or its world is loaded again. And which mobs may
// be one at all.
class BotMarkTest {
    @Test
    void theMarkComesBackAsItWasWritten() {
        BotMark full = new BotMark("mypack:patrol", "mypack:veteran", "mypack:undead", 17, true, AiSkill.VETERAN,
                new BotKit.Senses(64.5, 120.0, 1.5, 20, 60, 400));
        assertEquals(full, BotMark.read(full.write()));
        assertEquals(64.5, full.profile().viewRange());
        BotMark bare = new BotMark(null, null, null, 0, false, null, BotKit.Senses.NONE);
        assertEquals(bare, BotMark.read(bare.write()));
        assertEquals(AiProfile.SOLDIER, bare.profile());
    }

    @Test
    void aMarkThatCannotBeReadIsNone() {
        assertNull(BotMark.read(null));
        assertNull(BotMark.read(""));
        assertNull(BotMark.read("{\"raid\": \"many\"}"));
        assertNull(BotMark.read("[1]"));
        assertNull(BotMark.read("{\"group\""));
    }

    @Test
    void mobsOfAPersonsSizeWillDo() {
        // zombie, skeleton, piglin, creeper, an FBI agent, a crouched one's box is not asked
        for (double[] s : new double[][] {{0.6F, 1.95F}, {0.6F, 1.99F}, {0.6F, 1.95F}, {0.6F, 1.7F}, {0.6F, 1.8F}}) assertNull(AiFit.size(s[0], s[1]));
        assertEquals("is taller than 2 blocks: it does not fit where a person does", AiFit.size(0.7F, 2.4F), "a wither skeleton");
        assertEquals("is wider than 0.9 of a block: it does not fit where a person does", AiFit.size(1.4F, 1.6F), "a horse");
        assertEquals("is lower than 1.5 blocks: it is not a person's size", AiFit.size(1.4F * 0.5F, 0.9F), "a spider");
        assertNull(AiFit.why(0.6F, 1.95F, false, true));
        assertNotNull(AiFit.why(0.6F, 1.95F, false, false));
        assertEquals("is a baby", AiFit.why(0.3F, 0.98F, true, true));
    }
}
