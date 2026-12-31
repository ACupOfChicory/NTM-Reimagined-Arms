package acup.ntmarms;

/**
 * Vanilla's armour points of worn pieces when the setting that takes them off combat sets (balance.vanilla0, the whole
 * balance's) changes in a running game. The game puts a piece's points on as it is put on and takes them off by the list
 * of the piece taken off, as that is then: put on with points and taken off without any in its list, they stay on a bare
 * body. So on a change the points of every place are put on anew.
 */
public final class ArmorPoints {
    /** head, chest, legs, feet */
    public static final int PLACES = 4;

    /** a creature as the game keeps its points: under one name for each place, whichever piece is there */
    public interface Wearer {
        /** the place's points go, whichever piece they are of */
        void clear(int place);

        /** the points of the piece worn there now, by the present setting (none worn: none) */
        void put(int place);
    }

    private Boolean was;

    /** asked once a tick: the setting is not what it was the last time */
    public boolean changed(boolean now) {
        boolean out = was != null && was != now;
        was = now;
        return out;
    }

    /** the game is over: the next one's first answer is no change */
    public void forget() {
        was = null;
    }

    public static void again(Wearer wearer) {
        for (int i = 0; i < PLACES; i++) {
            wearer.clear(i);
            wearer.put(i);
        }
    }
}
