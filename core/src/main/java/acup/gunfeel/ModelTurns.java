package acup.gunfeel;

/** How far a drawn model has turned since its pose was caught, on numbers alone (26.2's ModelHits reads the mob). */
final class ModelTurns {
    private ModelTurns() {}

    // How a mob's renderer turns it. Vanilla's turn a mob by its body, and so do most of NTM's (glyphids, Mask Man, the
    // crabs); five do not. The hunter chopper is drawn by its yRot, the usual way round; its body follows yRot only while
    // it moves, so a chopper that aims from where it hangs turns its model and not its body. The plastic bag is drawn by
    // yRot the other way round; its body follows yRot only in water (Squid.aiStep). NTM's worm draws each piece by its
    // yRot the other way round, and the body does not follow (the head sets yRot from its motion every tick). The FBI
    // drone is drawn at a fixed angle of its id, the UFO spins 5 degrees a tick, whatever their body does.
    enum Turn { BODY, YAW, YAW_BACK, WORM, FIXED, SPIN }

    static double turnAngle(Turn turn, boolean client, float body, float yRotNow, long now, float yaw, float bodyYaw, float yRot, long tick) {
        return switch(turn) {
            case BODY -> turnAngle(client, body, yaw, bodyYaw);
            // taken at the drawn yRot: turned by yRot alone, as the body is (the client's body is not sent)
            case YAW -> turnAngle(client, yRotNow, yaw, yRot);
            case YAW_BACK -> -turnAngle(client, yRotNow, yaw, yRot);
            // the worm's bodies on the client and the server go each their own way: by yRot alone
            case WORM -> -Math.toRadians(wrapDegrees(yRotNow - yRot));
            case FIXED -> 0;
            case SPIN -> -Math.toRadians(wrapDegrees((float)(5 * Math.floorMod(now - tick, 72L))));
        };
    }

    // Клиент сохраняет исходную интерполяцию и добавляет лишь движение корня после захвата.
    // Сервер доворачивает от фактического угла полученной по сети геометрии.
    static double turnAngle(boolean client, float currentYaw, float capturedYaw, float anchorYaw) {
        return Math.toRadians(wrapDegrees(currentYaw - (client ? anchorYaw : capturedYaw)));
    }

    // the game's Mth.wrapDegrees(float), word for word
    static float wrapDegrees(float degrees) {
        float f = degrees % 360.0F;
        if (f >= 180.0F) f -= 360.0F;
        if (f < -180.0F) f += 360.0F;
        return f;
    }

    // a point turned back by an angle (its y stays); cos and sin are one for a pose's many parts
    static double unturnX(double x, double z, double cos, double sin) {
        return cos * x + sin * z;
    }

    static double unturnZ(double x, double z, double cos, double sin) {
        return -sin * x + cos * z;
    }

    // a part's box turned and moved by position
    static ModelBox world(ModelBox box, double cos, double sin, double px, double py, double pz) {
        return new ModelBox(box.part(),
                unturnX(box.x(), box.z(), cos, sin) + px, box.y() + py, unturnZ(box.x(), box.z(), cos, sin) + pz,
                unturnX(box.ux(), box.uz(), cos, sin), box.uy(), unturnZ(box.ux(), box.uz(), cos, sin),
                unturnX(box.vx(), box.vz(), cos, sin), box.vy(), unturnZ(box.vx(), box.vz(), cos, sin),
                unturnX(box.wx(), box.wz(), cos, sin), box.wy(), unturnZ(box.wx(), box.wz(), cos, sin), box.mesh());
    }
}
