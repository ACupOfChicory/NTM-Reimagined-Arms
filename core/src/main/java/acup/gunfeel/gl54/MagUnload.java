package acup.gunfeel.gl54;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.CoreServices;
import acup.gunfeel.host.MagShelf;

// One magazine unloaded into the player's inventory; what does not fit falls at the player's feet. A lone magazine
// is replaced in the hand, never shrunk: the game's transformed stack would otherwise wipe a grenade put in its slot.
public final class MagUnload {
    private static final class Ports {
        static final MagShelf SHELF = CoreServices.load(MagShelf.class, MagShelf.MISSING);
    }

    private MagUnload() {
    }

    public static void give(Object inv, Object stack) {
        give(inv, stack, Ports.SHELF);
    }

    static void give(Object inv, Object stack, MagShelf p) {
        if (p.isEmpty(stack)) return;
        p.add(inv, stack);
        if (!p.isEmpty(stack)) p.drop(inv, stack);
    }

    public static @Nullable Object use(Object inv, Object held) {
        return use(inv, held, Ports.SHELF);
    }

    static @Nullable Object use(Object inv, Object held, MagShelf p) {
        List<String> rounds = p.rounds(held);
        for (String kind : rounds) {
            Object grenade = p.grenade(kind);
            if (grenade != null) give(inv, grenade, p);
        }
        Object empty = p.magazine(List.of());
        if (p.getCount(held) == 1) return empty;
        p.shrink(held, 1);
        give(inv, empty, p);
        return null;
    }
}
