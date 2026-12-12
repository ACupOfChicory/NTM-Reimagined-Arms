package acup.gunfeel;

import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.render.RenderFrame1710;

/** The client's render port for {@link Wiring}, which names no client class itself. */
final class RenderPortClient {
    private RenderPortClient() {
    }

    static RenderPort port() {
        return RenderFrame1710.PORT;
    }
}
