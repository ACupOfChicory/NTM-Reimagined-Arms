package acup.gunfeel.host.render;

import java.util.List;

import acup.gunfeel.gl54.GrenadeKind;

// The radial menu's ammo data, read by the host version.
public interface RadialEntries {
    int INFINITE = -1;

    // Hide count labels for the stand; 26.2: HudShots.skip == 3.
    boolean hideCount();

    // Reserve count, or INFINITE; 26.2: AmmoLock.count.
    int count(int choice);

    // Null when the choice has no icon, as for an empty ammo stack.
    // 26.2: ammoStack().getHoverName().getString(), with null/empty checks.
    String name(int choice);

    // Whether this choice is a GL-54 entry; 26.2: instanceof GrenadeType.
    boolean grenades(int choice);

    // Magazine count for a GL-54 entry, or INFINITE; 26.2: GrenadeType.magazines.
    int magazines(int choice);

    // Grenades in firing order, or null; 26.2: GrenadeType.contents.
    List<String> contents(int choice);

    // Magazine kind, including mixed/empty; 26.2: GrenadeType.contentsKind().
    String contentsKind(int choice);

    // The grenade kind, or null; 26.2: GrenadeType.grenade().
    GrenadeKind grenade(int choice);
}
