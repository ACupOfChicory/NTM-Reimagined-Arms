package acup.gunfeel;

import acup.gunfeel.host.Body;

/** An entity, as the keeper of its one Body (MixinEntityBody). */
public interface BodyOwner {
    Body gunfeel$body();
}
