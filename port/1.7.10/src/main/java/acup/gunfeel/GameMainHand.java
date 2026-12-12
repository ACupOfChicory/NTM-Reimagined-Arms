package acup.gunfeel;

/** The main hand for core (MainHand): 1.7.10 has only the right one. */
final class GameMainHand implements MainHand {
    @Override
    public boolean left() {
        return false;
    }
}
