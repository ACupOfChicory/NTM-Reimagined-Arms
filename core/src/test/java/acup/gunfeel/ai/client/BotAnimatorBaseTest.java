package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiPoseBase;
import acup.gunfeel.ai.AiPoseView;

/** The shared animator runs on captured numbers alone; the game supplies only clip and gait readers. */
class BotAnimatorBaseTest {
    private record Pose(byte stance, byte lean, byte prevLean, int leanTick, byte arms, byte action, int actionTick,
            short actionTicks, byte alert) implements AiPoseView {
    }

    @Test
    void framesNeedNoGameAndTheObjectKeyKeepsTheirHistory() {
        BotAnimatorBase.clips(name -> null);
        BotGaitOverride.source(id -> null);
        BotGaitOverride.BY_ENTITY = BotGaitOverride.OWN;
        BotAnimatorBase.Seen seen = new BotAnimatorBase.Seen();
        seen.tickCount = 100;
        seen.onGround = true;
        seen.maxHealth = seen.health = 20F;
        Pose standing = new Pose(AiPoseBase.STAND, (byte) 0, (byte) 0, 0, AiPoseBase.HOLD, AiPoseBase.NONE,
                0, (short) 0, AiPoseBase.CALM);
        Pose crouched = new Pose(AiPoseBase.CROUCH, (byte) 0, (byte) 0, 0, AiPoseBase.AIM, AiPoseBase.RELOAD,
                100, (short) 40, AiPoseBase.FIGHT);
        Object key = new Object();
        BotAnimatorBase.Frame first = BotAnimatorBase.frame(key, seen, standing, 100, 0F, false);
        assertEquals(0F, first.crouch());
        BotAnimatorBase.Frame changed = BotAnimatorBase.frame(key, seen, crouched, 101, 0F, false);
        assertTrue(changed.crouch() > 0F && changed.crouch() < 1F);
        BotAnimatorBase.Frame second = BotAnimatorBase.frame(key, seen, crouched, 101, 0F, false);
        assertEquals(Float.floatToIntBits(changed.crouch()), Float.floatToIntBits(second.crouch()));
        BotAnimatorBase.Frame fresh = BotAnimatorBase.frame(new Object(), seen, crouched, 101, 0F, false);
        assertEquals(1F, fresh.crouch());
        assertEquals(1F, fresh.arm(AiPoseBase.AIM));
        assertEquals(-1F, fresh.deathSec());
        assertFalse(Float.isNaN(fresh.bodyYaw()));
        assertNull(fresh.kick());
    }

    @Test
    void theOwnFunctionTracksTheInstalledSourceAndAnOverrideCanBeRestored() {
        BotGaitOverride value = BotGaitOverride.all("walk", 3F, 0.45F, true);
        var own = BotGaitOverride.OWN;
        try {
            BotGaitOverride.source(id -> id == 7 ? value : null);
            BotGaitOverride.BY_ENTITY = own;
            assertEquals(value, BotGaitOverride.of(7));
            assertNull(BotGaitOverride.of(8));
            BotGaitOverride.BY_ENTITY = id -> null;
            assertNull(BotGaitOverride.of(7));
            BotGaitOverride.BY_ENTITY = own;
            assertEquals(value, BotGaitOverride.of(7));
        } finally {
            BotGaitOverride.source(id -> null);
            BotGaitOverride.BY_ENTITY = own;
        }
    }
}
