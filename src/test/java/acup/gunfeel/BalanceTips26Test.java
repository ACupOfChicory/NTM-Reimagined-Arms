package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

/** The game's armour points leave a piece's tooltip with their heading, wherever in it they stand. */
class BalanceTips26Test {
    @BeforeAll
    static void registries() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) f.get(null);
        // the game's registries without a game: a loader in production with no mods (as GunHitTilt26Test)
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field now = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {now, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) now.get(null);
        Object was = current.get(), loader = unsafe.allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
    }

    private static final Component NAME = Component.literal("Plate"), BLANK = Component.empty(), BODY = Component.translatable("item.modifiers.chest"),
            ARMOR = gives("armor"), TOUGH = gives("armor_toughness"), SPEED = gives("movement_speed"), LAST = Component.literal("Standard Arsenal");

    private static Component gives(String attribute) {
        return Component.translatable("attribute.modifier.plus.0", "6", Component.translatable("attribute.name." + attribute));
    }

    private static void left(List<Component> want, Component... lines) {
        List<Component> got = new ArrayList<>(List.of(lines));
        BalanceTips.dropArmorPoints(got);
        assertEquals(want, got);
    }

    @Test
    void theHeadingGoesWithItsLastLine() {
        left(List.of(NAME), NAME, BLANK, BODY, ARMOR, TOUGH);
        left(List.of(NAME, LAST), NAME, BLANK, BODY, ARMOR, TOUGH, LAST);
        left(List.of(NAME), NAME, BODY, ARMOR);
        left(List.of(), BLANK, BODY, ARMOR);
    }

    @Test
    void whatElseThePieceGivesStays() {
        left(List.of(NAME, BLANK, BODY, SPEED), NAME, BLANK, BODY, ARMOR, SPEED, TOUGH);
        left(List.of(NAME, BLANK, BODY, SPEED), NAME, BLANK, BODY, SPEED);
        left(List.of(NAME, BLANK, BODY), NAME, BLANK, BODY);
    }
}
