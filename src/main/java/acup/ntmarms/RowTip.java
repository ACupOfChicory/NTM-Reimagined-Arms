package acup.ntmarms;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

final class RowTip {
    private static final int REMEMBERED = 512;
    private static final Map<List<String>, Map<String, List<String>>> KNOWN = new HashMap<>();
    private static boolean busy;

    private RowTip() {
    }

    static void tooltip(ItemTooltipEvent e) {
        ItemStack gun = e.getItemStack();
        if (e.getEntity() == null || !RowFile.reads(id(gun))) return;
        StackRows.Mark mark = gun.get(StackRows.MARK.get());
        if (mark != null) {
            Map<String, String> by = RowFile.now().by();
            if (StackRows.of(gun) != null && !mark.by().isEmpty() && !by.isEmpty())
                BalanceTips.addUnderGun(e.getToolTip(), List.of(Component.literal(own(by).replace("%s", mark.by())).withStyle(ChatFormatting.GRAY)));
            return;
        }
        List<String> mods = new ArrayList<>();
        for (ItemStack mod : XWeaponModManager.getUpgradeItems(gun, 0)) if (mod != null && !mod.isEmpty()) mods.add(id(mod));
        if (mods.isEmpty()) return;
        mods.add(id(gun));
        mods.sort(null);
        Map<String, List<String>> says = KNOWN.get(mods);
        if (says == null) look(List.copyOf(mods));
        else if (!says.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.empty());
            for (String line : own(says))
                lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            BalanceTips.addUnderGun(e.getToolTip(), lines);
        }
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static <T> T own(Map<String, T> byLanguage) {
        T own = byLanguage.get(Minecraft.getInstance().getLanguageManager().getSelected());
        return own == null ? byLanguage.values().iterator().next() : own;
    }

    private static void look(List<String> mods) {
        if (busy) return;
        busy = true;
        CompletableFuture.supplyAsync(() -> RowText.of(mods), Util.backgroundExecutor()).whenCompleteAsync((says, failed) -> {
            busy = false;
            if (KNOWN.size() >= REMEMBERED) KNOWN.clear();
            KNOWN.put(mods, failed == null ? says : Map.of());
        }, Minecraft.getInstance());
    }
}
