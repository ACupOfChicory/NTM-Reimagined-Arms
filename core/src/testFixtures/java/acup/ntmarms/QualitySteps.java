package acup.ntmarms;

/** For tests: something done at a quality step, the step as it was after it. */
public final class QualitySteps {
    private QualitySteps() {
    }

    public static void at(Quality q, Runnable what) {
        Quality was = Quality.now();
        Quality.read(q.id);
        try {
            what.run();
        } finally {
            Quality.read(was.id);
        }
    }
}
