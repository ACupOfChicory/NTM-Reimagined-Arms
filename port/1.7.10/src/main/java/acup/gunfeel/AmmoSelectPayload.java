package acup.gunfeel;

/** client to server: the ammo menu's choice for the gun in the main hand, NTM's number of the round (26.2: AmmoSelectPayload) */
public record AmmoSelectPayload(int id) {
    public static final Net.Kind<AmmoSelectPayload> KIND = Net.toServer("ammo_select", (p, out) -> out.writeVarIntToBuffer(p.id),
            in -> new AmmoSelectPayload(in.readVarIntFromBuffer()), (player, p) -> AmmoLock.select(player, p.id));
}
