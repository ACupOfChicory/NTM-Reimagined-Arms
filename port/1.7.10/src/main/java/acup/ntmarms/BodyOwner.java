package acup.ntmarms;

import acup.ntmarms.host.Body;

/** An entity, as the keeper of its one Body (MixinEntityBody). */
public interface BodyOwner {
    Body ntmarms$body();
}
