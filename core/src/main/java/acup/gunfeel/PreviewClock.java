package acup.gunfeel;

public final class PreviewClock {
    private double position, speed = .25;
    private long sampled;
    private boolean playing;
    public void sampled(long now) { sampled = now; }
    public int millis(long now, int duration) {
        return millis(now, () -> duration);
    }
    public int millis(long now, java.util.function.IntSupplier duration) {
        if (playing && sampled != 0) {
            position += (now-sampled)/1e6*speed;
            if (position > duration.getAsInt()) position %= duration.getAsInt();
        }
        sampled = now;
        return (int)Math.round(position);
    }
    void seek(double time, long now, int duration) { position = Math.clamp(time,0,duration); sampled=now; }
    void seek(double time, int duration, java.util.function.LongSupplier now) { position = Math.clamp(time,0,duration); sampled=now.getAsLong(); }
    void play(boolean value, long now, int duration) { millis(now, duration); playing=value; }
    void speed(double value, long now, int duration) { millis(now, duration); speed=value; }
    void play(boolean value, long now, java.util.function.IntSupplier duration) { millis(now, duration); playing=value; }
    void speed(double value, long now, java.util.function.IntSupplier duration) { millis(now, duration); speed=value; }
    public void clear() { playing=false; position=0; sampled=0; }
}
