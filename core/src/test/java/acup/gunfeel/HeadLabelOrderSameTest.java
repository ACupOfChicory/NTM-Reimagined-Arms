package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** HeadLabelOrder against HeadLabels.next as it was (main c69f232): its loop word for word, MobSmoke and the store as arrays. */
class HeadLabelOrderSameTest {
    private static int selected;
    private static boolean suspended;

    private static void old(int current, boolean[] labelled, int direction, boolean unlabeled) {
        int size=labelled.length;
        for(int step=1;step<=size;step++) {
            int index=Math.floorMod(current+direction*step,size);
            if(!unlabeled || !labelled[index]) { selected=index; return; }
        }
        suspended=true;
    }

    @Test
    void sameTurnOnEveryList() {
        var random = new Random(11);
        for (int size = 0; size <= 9; size++) for (int trial = 0; trial < 200; trial++) {
            boolean[] labelled = new boolean[size];
            int kind = trial % 4;
            for (int i = 0; i < size; i++) labelled[i] = kind == 1 || (kind == 2 && random.nextBoolean());
            int current = size == 0 ? 0 : random.nextInt(size);
            int direction = random.nextBoolean() ? 1 : -1;
            boolean unlabeled = trial % 2 == 0;
            selected = -7; suspended = false;
            old(current, labelled, direction, unlabeled);
            int now = HeadLabelOrder.next(current, size, direction, unlabeled, i -> labelled[i]);
            String what = size + " " + current + " " + direction + " " + unlabeled + " " + java.util.Arrays.toString(labelled);
            assertEquals(suspended, now < 0, what);
            if (!suspended) assertEquals(selected, now, what);
        }
    }
}
