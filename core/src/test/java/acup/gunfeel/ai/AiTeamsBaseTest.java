package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.pack.BotPack;
import acup.gunfeel.ai.pack.PackFiles;
import acup.gunfeel.ai.pack.PackKnown;
import acup.gunfeel.host.Body;

// who fights whom, off the game: bodies of a team, players or not, tagged or not, AI mobs where the level's registry has them
class AiTeamsBaseTest {
    private final Object level = new Object(), elsewhere = new Object();
    private final AiBotsBase.PerLevelBase<AiBotBase> registry = new AiBotsBase.PerLevelBase<>();
    private int ids;

    private Body body(@Nullable String team, boolean player, boolean tagged, Object in) {
        int id = ++ids;
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "id" -> id;
            case "team" -> team == null ? null : new String(team);
            case "player" -> player;
            case "tagged" -> tagged && AiTeamsBase.TARGET_TAG.equals(a[0]);
            case "level" -> in;
            case "x", "y", "z" -> 0.0;
            case "hashCode" -> id;
            case "equals" -> p == a[0];
            default -> throw new AssertionError("not asked: " + m.getName());
        });
    }

    /** an AI mob of the level: in its registry */
    private Body bot(@Nullable String team) {
        Body b = body(team, false, false, level);
        registry.bots.put(b.id(), AiBotBaseTest.bot(b));
        AiBotsBase.LEVELS.put(level, registry);
        return b;
    }

    @AfterEach
    void forget() {
        AiBotsBase.LEVELS.remove(level);
    }

    @Test
    void players() {
        Body red = bot("red"), loner = bot(null);
        assertTrue(AiTeamsBase.enemy(red, body(null, true, false, level)), "a player with no team");
        assertTrue(AiTeamsBase.enemy(red, body("blue", true, false, level)));
        assertFalse(AiTeamsBase.enemy(red, body("red", true, false, level)), "its team's, by name (another String)");
        assertTrue(AiTeamsBase.enemy(loner, body("red", true, false, level)), "one with no team fights every player");
        assertTrue(AiTeamsBase.own(red, body("red", true, false, level)));
        assertFalse(AiTeamsBase.own(loner, body(null, true, false, level)));
        assertFalse(AiTeamsBase.own(red, body("blue", true, false, level)));
    }

    @Test
    void aiMobs() {
        Body red = bot("red"), red2 = bot("red"), blue = bot("blue"), loner = bot(null);
        assertFalse(AiTeamsBase.enemy(red, red), "not itself");
        assertFalse(AiTeamsBase.own(red, red));
        assertTrue(AiTeamsBase.enemy(red, blue));
        assertFalse(AiTeamsBase.enemy(red, red2));
        assertTrue(AiTeamsBase.own(red, red2));
        assertFalse(AiTeamsBase.enemy(red, loner), "AI mobs with no team are nobody's enemy");
        assertFalse(AiTeamsBase.enemy(loner, red));
        assertTrue(AiTeamsBase.own(red, loner), "kept out of its line of fire");
        assertFalse(AiTeamsBase.own(red, blue));
    }

    @Test
    void notInTheRegistry() {
        Body red = bot("red");
        // a mob of another team that is no AI mob, one in another level, one of an AI mob's id with another body
        assertFalse(AiTeamsBase.enemy(red, body("blue", false, false, level)));
        assertFalse(AiTeamsBase.enemy(red, body("blue", false, false, elsewhere)));
        Body stranger = body("blue", false, false, level);
        registry.bots.put(stranger.id(), AiBotBaseTest.bot(body("blue", false, false, level)));
        assertFalse(AiTeamsBase.enemy(red, stranger), "its id, another body: not that mob");
        assertFalse(AiTeamsBase.own(red, stranger));
    }

    @Test
    void tagged() {
        Body red = bot("red");
        assertTrue(AiTeamsBase.enemy(red, body("red", false, true, level)), "the stands' targets: everyone's, its team or not");
        assertTrue(AiTeamsBase.enemy(bot(null), body(null, false, true, elsewhere)));
    }

    private Body bot(@Nullable String team, @Nullable String side) {
        Body b = bot(team);
        AiBotsBase.of(b).side = side;
        return b;
    }

    /** factions: raiders fight all; guards help players, leave traders alone, hate the team red; traders name no one but players, neutral */
    private static void sides() {
        PackFiles f = new PackFiles();
        f.put(PackFiles.Kind.FACTION, "a:raiders", "raiders", "{ \"default_relation\": \"hostile\" }");
        f.put(PackFiles.Kind.FACTION, "a:guards", "guards", "{ \"relations\": { \"players\": \"ally\", \"team:red\": \"hostile\" } }");
        f.put(PackFiles.Kind.FACTION, "a:traders", "traders", "{ \"relations\": { \"players\": \"neutral\" } }");
        BotPack p = BotPack.read(f, PackKnown.ALL);
        assertTrue(p.problems.isEmpty(), p.problems.toString());
        BotPack.set(p);
    }

    @AfterEach
    void noSides() {
        BotPack.set(BotPack.EMPTY);
    }

    @Test
    void aSideFightsWhomItsRelationsSay() {
        sides();
        Body raider = bot(null, "a:raiders"), guard = bot(null, "a:guards"), guard2 = bot(null, "a:guards"), trader = bot(null, "a:traders");
        Body loner = bot(null), red = bot("red"), player = body(null, true, false, level), redPlayer = body("red", true, false, level);
        fights(raider, guard, true);
        fights(raider, trader, true);
        fights(raider, loner, true);
        fights(guard, guard2, false);
        fights(guard, trader, false);
        fights(guard, loner, false);
        fights(guard, red, true);
        assertTrue(AiTeamsBase.enemy(raider, player));
        assertFalse(AiTeamsBase.enemy(guard, player));
        assertTrue(AiTeamsBase.own(guard, player), "a friend's line of fire is kept clear with no team of the game's");
        assertTrue(AiTeamsBase.mate(guard, player));
        assertTrue(AiTeamsBase.enemy(guard, redPlayer));
        assertFalse(AiTeamsBase.enemy(trader, player));
        assertTrue(AiTeamsBase.own(trader, player));
        assertFalse(AiTeamsBase.mate(trader, player), "left alone, not healed");
        assertTrue(AiTeamsBase.mate(guard, guard2));
        assertFalse(AiTeamsBase.mate(guard, trader));
        // the stands' targets are everyone's enemy still
        assertTrue(AiTeamsBase.enemy(guard, body(null, false, true, level)));
    }

    private static void fights(Body a, Body b, boolean want) {
        assertEquals(want, AiTeamsBase.enemy(a, b));
        assertEquals(want, AiTeamsBase.enemy(b, a), "the same from the other end");
        assertEquals(!want, AiTeamsBase.own(a, b));
    }

    @Test
    void oneTeamOfTheGamesIsFriendsWhateverTheSides() {
        sides();
        Body raider = bot("blue", "a:raiders"), guard = bot("blue", "a:guards");
        fights(raider, guard, false);
        assertFalse(AiTeamsBase.enemy(raider, body("blue", true, false, level)));
    }

    @Test
    void aGroupWithNoFactionFightsPlayersAlone() {
        Body a = bot(null, "a:patrol"), b = bot(null, "a:others"), loner = bot(null), player = body(null, true, false, level);
        fights(a, b, false);
        fights(a, loner, false);
        assertTrue(AiTeamsBase.enemy(a, player));
        assertFalse(AiTeamsBase.mate(a, b));
    }

    @Test
    void aNeutralSideFightsBackForAWhile() {
        sides();
        Body trader = bot(null, "a:traders"), trader2 = bot(null, "a:traders"), guard = bot(null, "a:guards"), player = body(null, true, false, level);
        AiTeamsBase.wronged(AiBotsBase.of(trader), player, 1000);
        assertTrue(AiTeamsBase.enemy(trader, player));
        assertFalse(AiTeamsBase.own(trader, player));
        assertTrue(AiTeamsBase.enemy(trader2, player), "its mates about too");
        assertFalse(AiTeamsBase.enemy(guard, player), "another side's do not");
        AiTeamsBase.forgive(AiBotsBase.of(trader), 1000 + AiTeamsBase.GRUDGE - 1);
        assertTrue(AiTeamsBase.enemy(trader, player));
        AiTeamsBase.forgive(AiBotsBase.of(trader), 1000 + AiTeamsBase.GRUDGE);
        assertFalse(AiTeamsBase.enemy(trader, player));
        // a friend's stray shot is forgiven at once
        AiTeamsBase.wronged(AiBotsBase.of(guard), player, 1000);
        assertFalse(AiTeamsBase.enemy(guard, player));
    }
}
