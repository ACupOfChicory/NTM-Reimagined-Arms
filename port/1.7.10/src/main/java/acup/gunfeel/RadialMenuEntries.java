package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.host.render.RadialEntries;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

// (the GL-54, whose magazines 26.2 lists here too, is not on 1.7.10 yet: no entry is its)
final class RadialMenuEntries implements RadialEntries {
    @Nullable List<BulletConfig> items;

    /** one item of the choice's ammo, null for none */
    @Nullable ItemStack stack(int choice) {
        BulletConfig b = items.get(choice);
        return b.ammo == null ? null : b.ammo.toStack();
    }

    @Override
    public boolean hideCount() {
        return Wiring.checks().hudSkip() == 3;
    }

    @Override
    public int count(int choice) {
        return AmmoLock.count(items.get(choice), Minecraft.getMinecraft().thePlayer.inventory);
    }

    @Override
    public @Nullable String name(int choice) {
        ItemStack s = stack(choice);
        return s == null || s.getItem() == null ? null : s.getDisplayName();
    }

    @Override
    public boolean grenades(int choice) {
        return false;
    }

    @Override
    public int magazines(int choice) {
        return 0;
    }

    @Override
    public @Nullable List<String> contents(int choice) {
        return null;
    }

    @Override
    public String contentsKind(int choice) {
        throw new IllegalStateException("no grenades");
    }

    @Override
    public @Nullable GrenadeKind grenade(int choice) {
        return null;
    }
}
