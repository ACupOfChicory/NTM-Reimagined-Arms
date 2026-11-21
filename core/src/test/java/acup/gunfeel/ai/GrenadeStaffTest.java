package acup.gunfeel.ai;

import java.util.Collection;
import java.util.List;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;

/** Flight-only fixtures fail if they start reading soldier state. */
interface GrenadeStaffTest extends AiGrenadesBase.Staff {
    @Override default Collection<? extends AiBotBase> bots(Object level) { return List.of(); }
    @Override default EntityView entities(Object level) { throw new AssertionError(); }
    @Override default TacticalMapBase map(Object level) { throw new AssertionError(); }
    @Override default boolean own(Body mob, Body other) { throw new AssertionError(); }
    @Override default CoverQuery.Spot spot(AiBotBase bot) { throw new AssertionError(); }
    @Override default boolean soldier(AiBotBase bot) { throw new AssertionError(); }
    @Override default boolean downFor(AiBotBase bot, Body grenade) { throw new AssertionError(); }
    @Override default double downShield(AiBotBase bot, long tick) { throw new AssertionError(); }
    @Override default String downWhy(AiBotBase bot, long tick) { throw new AssertionError(); }
    @Override default String throwNote(AiBotBase bot) { throw new AssertionError(); }
    @Override default void appendThrowNote(AiBotBase bot, String text) { throw new AssertionError(); }
    @Override default boolean keeps(Object level, AiBotBase bot, int id, Object burst, VoxelRay.Source src, int kind) { throw new AssertionError(); }
}
