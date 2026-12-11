package acup.gunfeel;

import java.util.function.IntPredicate;

/** The head labels' paging through the mobs: the next one round the list, or the next one not yet labelled. */
public final class HeadLabelOrder {
    private HeadLabelOrder() {}
    /** The index to turn to from {@code current}, or -1 when every mob is labelled (the labelling stops). */
    public static int next(int current,int size,int direction,boolean unlabeled,IntPredicate done) {
        for(int step=1;step<=size;step++) {
            int index=Math.floorMod(current+direction*step,size);
            if(!unlabeled || !done.test(index)) return index;
        }
        return -1;
    }
}
