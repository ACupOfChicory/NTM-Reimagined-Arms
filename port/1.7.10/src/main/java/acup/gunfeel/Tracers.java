package acup.gunfeel;

// stub until the tracers and the holes are ported (26.2: Tracers): no holes yet, so none to clear
public final class Tracers {
    /** /gunfeel holedebug: every hit and how its hole was placed, to the log ("[holedebug]") */
    public static volatile boolean debugHoles;

    private Tracers() {
    }

    /** /gunfeel clearholes: how many were cleared */
    public static int clearHoles() {
        return 0;
    }
}
