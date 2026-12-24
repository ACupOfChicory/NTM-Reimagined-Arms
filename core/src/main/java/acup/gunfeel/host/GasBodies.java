package acup.gunfeel.host;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.gas.GasProtection;
import acup.gunfeel.gas.GasState;
import acup.gunfeel.smoke.SmokeCloud;

/**
 * The living as {@code GasServerBase} asks for them: who is in a cloud's box, the gases' state kept on each, the
 * armour's protection and what the gases do to them (damage, slowing, the effects, the packets). Each method is one
 * thing the gases' tick did in the game itself before it went to core, in the same order and number of reads; the
 * decisions (how much, whether, when) are core's. A living one is its {@link Body}; a level the version's object.
 */
public interface GasBodies {
    /** The effects {@link #refresh} keeps on. */
    int NAUSEA = 0, DARKNESS = 1;

    /**
     * The living in the box, alive and not watching only, into out in the game's order (26.2:
     * getEntitiesOfClass(LivingEntity, new AABB(..), isAlive && !isSpectator), each as its EntityBody).
     */
    void near(Object level, double x0, double y0, double z0, double x1, double y1, double z1, List<Body> out);

    /**
     * The one a cloud leaves alone now (its own thrower, for a while), by its {@link Body#id}, or -1 (26.2:
     * ChemClouds.spares; NTM's gas switch is checked in core, ChemCloudsBase.spares).
     */
    int spared(Object level, SmokeCloud cloud);

    /** The block it stands in, as the floor's key ({@code GasFloor.key}; 26.2: blockPosition().asLong()). */
    long floorKey(Body b);

    /** In water or rain (26.2: isInWaterOrRain). */
    boolean wetOrRain(Body b);

    /** Its gases' state, made when it has none (26.2: getData(GasAttach.STATE)). */
    GasState state(Body b);

    /** Its gases' state, null when it has none (26.2: getExistingDataOrNull(GasAttach.STATE)). */
    @Nullable GasState existing(Body b);

    /** Its state dropped, the gas's slowing taken off (26.2: removeModifier(SLOW_ID) on its speed, removeData). */
    void drop(Body b);

    /** What it wears on its head, the version's stack, read once a step (26.2: getItemBySlot(HEAD)). */
    Object head(Body b);

    /** A stack of {@link #head} is empty (26.2: ItemStack.isEmpty). */
    boolean empty(Object stack);

    /** Its helmet protects it against this (26.2: ArmorRegistry.hasProtection(e, HEAD, GasServer.hazard(p))). */
    boolean protects(Body b, GasProtection p);

    /** A full hazmat suit (26.2: ArmorUtil.checkForHazmat). */
    boolean hazmat(Body b);

    /** The share of a mask's filter left on a {@link #head} stack, 1 for none to wear (26.2: GasServer.filterLeft). */
    float filterLeft(Object stack);

    /** The armour slots that leave the skin bare to acid (26.2: GasServer.bareSlots: the four slots, GasModel.bareSlots). */
    int bareSlots(Body b);

    /** So many units of wear on its mask's filter (26.2: ArmorUtil.damageGasMaskFilter). */
    void wearFilter(Body b, int n);

    /** Its speed down by that share, put or updated (26.2: addOrUpdateTransientModifier(SLOW_ID, -by, ADD_MULTIPLIED_TOTAL)). */
    void slow(Body b, float by);

    /** The gas's slowing off it, if it is on (26.2: getModifier(SLOW_ID) != null, then removeModifier). */
    void unslow(Body b);

    /** It stops sprinting (26.2: setSprinting(false)). */
    void stopSprint(Body b);

    /** {@link #NAUSEA} or {@link #DARKNESS} kept on for 5 s (26.2: GasServer's refresh: given again under 3 s left). */
    void refresh(Body b, int effect);

    /** So many units of NTM's black lung (26.2: HbmLivingProps.incrementBlackLung). */
    void blackLung(Body b, int n);

    /** A player on the server, the one the packets below go to (26.2: instanceof ServerPlayer). */
    boolean serverPlayer(Body b);

    /** A player coughs: the packet, and the sound at it from the level's random (26.2: Cough payload, playSound PLAYER_HURT). */
    void cough(Object level, Body b);

    /** A player smells phosgene (26.2: the system message over the hotbar). */
    void smell(Body b);

    /**
     * The gas's damage, without the damage cooldown getting in the way, starting one or taking the gas's for the hurt it
     * is of (26.2: NTM's CLOUD damage, MAGIC without it; invulnerableTime 0 around hurtServer, it and lastHurt put back
     * after). {@code GasServerBase} marks it as the gas's around this.
     */
    void hurt(Object level, Body b, float hp);

    /** The HUD's numbers to a player (26.2: the State payload; {@code dose} is the asker's own copy). */
    void send(Body b, float[] dose, float k, boolean noSprint);

    GasBodies MISSING = new GasBodies() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no GasBodies here");
        }

        @Override public void near(Object level, double x0, double y0, double z0, double x1, double y1, double z1, List<Body> out) { throw none(); }
        @Override public int spared(Object level, SmokeCloud cloud) { throw none(); }
        @Override public long floorKey(Body b) { throw none(); }
        @Override public boolean wetOrRain(Body b) { throw none(); }
        @Override public GasState state(Body b) { throw none(); }
        @Override public @Nullable GasState existing(Body b) { throw none(); }
        @Override public void drop(Body b) { throw none(); }
        @Override public Object head(Body b) { throw none(); }
        @Override public boolean empty(Object stack) { throw none(); }
        @Override public boolean protects(Body b, GasProtection p) { throw none(); }
        @Override public boolean hazmat(Body b) { throw none(); }
        @Override public float filterLeft(Object stack) { throw none(); }
        @Override public int bareSlots(Body b) { throw none(); }
        @Override public void wearFilter(Body b, int n) { throw none(); }
        @Override public void slow(Body b, float by) { throw none(); }
        @Override public void unslow(Body b) { throw none(); }
        @Override public void stopSprint(Body b) { throw none(); }
        @Override public void refresh(Body b, int effect) { throw none(); }
        @Override public void blackLung(Body b, int n) { throw none(); }
        @Override public boolean serverPlayer(Body b) { throw none(); }
        @Override public void cough(Object level, Body b) { throw none(); }
        @Override public void smell(Body b) { throw none(); }
        @Override public void hurt(Object level, Body b, float hp) { throw none(); }
        @Override public void send(Body b, float[] dose, float k, boolean noSprint) { throw none(); }
    };
}
