package acup.gunfeel;

/**
 * Whether this is the server's thread (26.2: MinecraftServer.isSameThread; 1.7.10's server keeps no handle on its
 * thread, and its func_152345_ab is the client's). The thread is the one that ticks the levels: kept on the first tick
 * of the mod's that tells it ({@link #here}), again on every new server. Before that no thread is the server's: a
 * caller then takes the careful way (queues what it would do on the server thread).
 */
public final class ServerThread {
    private static volatile Thread server;

    private ServerThread() {
    }

    /** called on a server tick: this thread is the server's */
    public static void here() {
        Thread t = Thread.currentThread();
        if (server != t) server = t;
    }

    public static boolean is() {
        return Thread.currentThread() == server;
    }
}
