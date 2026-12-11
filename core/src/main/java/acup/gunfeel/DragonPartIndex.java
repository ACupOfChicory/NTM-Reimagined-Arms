package acup.gunfeel;

/**
 * Which of the ender dragon's eight sub-entities a model box belongs to: vanilla's damage takers are kept (head, neck,
 * body, three stretches of tail, two wings); only the surface a shot meets changes. 26.2's DragonModelParts picks the
 * wing by which one is nearer the box.
 */
public final class DragonPartIndex {
    /** A wing: the nearer of parts 6 and 7. */
    public static final int WING = -1;
    private DragonPartIndex() {}
    public static int index(String name) {
        int index=2;
        if(name.startsWith("root/head")) index=0;
        else if(name.startsWith("root/neck")) index=1;
        else if(name.startsWith("root/tail")) {
            String number=name.substring(9).split("/",2)[0];
            try { index=3+Math.min(2,Integer.parseInt(number)/4); } catch(NumberFormatException ignored) {}
        } else if(name.contains("wing")) index=WING;
        return index;
    }
}
