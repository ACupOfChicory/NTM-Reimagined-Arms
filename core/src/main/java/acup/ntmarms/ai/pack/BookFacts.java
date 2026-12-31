package acup.ntmarms.ai.pack;

import org.jspecify.annotations.Nullable;

/** Facts with the conditions any version answers alike: the hour, and what the world remembers of its raids. The rest is the version's. */
public abstract class BookFacts implements Facts {
    private final RaidBook book;
    private final String player;

    /** player: its id in the book */
    protected BookFacts(RaidBook book, String player) {
        this.book = book;
        this.player = player;
    }

    /** the world's clock, ticks: a night slept through moves it on */
    protected abstract long clock();

    /** {@link #number}, {@link #is} and {@link #count} of the conditions that are not here */
    protected abstract double gameNumber(String condition);

    protected abstract boolean gameIs(String condition, String id);

    protected abstract double gameCount(String condition, @Nullable String id);

    @Override
    public final double number(String condition) {
        switch (condition) {
            case "time": return Math.floorMod(clock(), When.DAY);
            case "day": return Math.floorDiv(clock(), When.DAY);
            case "moon_phase": return Math.floorMod(Math.floorDiv(clock(), When.DAY), 8L);
            default: return gameNumber(condition);
        }
    }

    @Override
    public final boolean is(String condition, String id) {
        return condition.equals("raid_active") ? book.count(id) > 0 : gameIs(condition, id);
    }

    @Override
    public final double count(String condition, @Nullable String id) {
        switch (condition) {
            case "raids_came": return book.count(RaidBook.What.CAME, id, player);
            case "raids_won": return book.count(RaidBook.What.WON, id, player);
            case "raids_lost": return book.count(RaidBook.What.LOST, id, player);
            case "days_since_raid": return book.days(id, player, clock());
            default: return gameCount(condition, id);
        }
    }
}
