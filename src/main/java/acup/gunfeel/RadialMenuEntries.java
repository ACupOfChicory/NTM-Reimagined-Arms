package acup.gunfeel;

import java.util.List;

import acup.gunfeel.gl54.GrenadeKind;
import acup.gunfeel.gl54.GrenadeType;
import acup.gunfeel.host.render.RadialEntries;
import com.hbm.items.weapon.sedna.BulletConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

final class RadialMenuEntries implements RadialEntries {
    List<BulletConfig> items;

    @Override
    public boolean hideCount() {
        return Wiring.checks().hudSkip() == 3;
    }

    @Override
    public int count(int choice) {
        return AmmoLock.count(items.get(choice), Minecraft.getInstance().player.getInventory());
    }

    @Override
    public String name(int choice) {
        ItemStack s = items.get(choice).ammoStack();
        return s == null || s.isEmpty() ? null : s.getHoverName().getString();
    }

    @Override
    public boolean grenades(int choice) {
        return items.get(choice) instanceof GrenadeType;
    }

    @Override
    public int magazines(int choice) {
        return ((GrenadeType) items.get(choice)).magazines;
    }

    @Override
    public List<String> contents(int choice) {
        return ((GrenadeType) items.get(choice)).contents;
    }

    @Override
    public String contentsKind(int choice) {
        return ((GrenadeType) items.get(choice)).contentsKind();
    }

    @Override
    public GrenadeKind grenade(int choice) {
        return ((GrenadeType) items.get(choice)).grenade();
    }
}
