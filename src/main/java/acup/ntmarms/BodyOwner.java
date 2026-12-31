package acup.ntmarms;

import acup.ntmarms.host.Body;

/** Every entity on 26.2 (MixinEntityBody): its one Body for core (EntityBody), made the first time it is asked for. */
public interface BodyOwner {
    Body ntmarms$body();
}
