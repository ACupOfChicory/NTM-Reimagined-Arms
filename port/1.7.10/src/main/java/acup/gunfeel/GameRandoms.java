package acup.gunfeel;

import java.util.Random;

/** 1.7.10's generator (java.util.Random) as core's GameRandom: each call is the same call on it. */
public final class GameRandoms {
    private GameRandoms() {
    }

    public static GameRandom of(Random r) {
        return new GameRandom() {
            @Override public long nextLong() { return r.nextLong(); }
            @Override public int nextInt(int bound) { return r.nextInt(bound); }
            @Override public double nextDouble() { return r.nextDouble(); }
            @Override public boolean nextBoolean() { return r.nextBoolean(); }
            @Override public float nextFloat() { return r.nextFloat(); }
            @Override public double nextGaussian() { return r.nextGaussian(); }
        };
    }
}
