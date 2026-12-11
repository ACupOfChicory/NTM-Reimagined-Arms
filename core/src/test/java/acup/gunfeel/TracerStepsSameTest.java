package acup.gunfeel;

/** Runs the shared K6 contract against the frozen 26.2 flight bodies. */
class TracerStepsSameTest extends TracerStepsContract {
    @Override protected void oldStep(Shot s, ClientLevel level, double t) { OldTracersFlight.flyStep(s, level, t); }
    @Override protected void oldStrike(Shot s) { OldTracersFlight.strike(s); }
}

