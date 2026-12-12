package acup.gunfeel;

/** client to server: the ammo key was tapped, lock or unlock the gun in the main hand (26.2: AmmoLockPayload) */
public record AmmoLockPayload() {
    public static final AmmoLockPayload INSTANCE = new AmmoLockPayload();
    public static final Net.Kind<AmmoLockPayload> KIND = Net.toServer("ammo_lock", (p, out) -> { }, in -> INSTANCE,
            (player, p) -> AmmoLock.toggle(player));
}
