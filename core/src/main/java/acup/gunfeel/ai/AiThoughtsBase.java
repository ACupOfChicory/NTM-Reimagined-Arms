package acup.gunfeel.ai;

/** The words shared by a soldier and its decision journal. */
public class AiThoughtsBase {
    /** why a soldier does what it does now: AiSoldier sets it where it decides; shown as it is */
    enum Why {
        IDLE("knows of nothing: stays"),
        SENTRY("knows of nothing: looks slowly round"),
        HIT("hit from out of sight: turns there"),
        HIT_COVER("to cover: hit from out of sight"),
        NOISE_COVER("to cover: a loud noise"),
        ALERT_HIT("watches where the hit came from"),
        ALERT_LOUD("watches a loud noise"),
        ALERT_SOUND("watches a sound"),
        ALERT_HIDE("in cover from a noise: hides, then looks out"),
        ALERT_PEEK("looks out where the noise came from"),
        SEEN_COVER("to cover: target in sight"),
        SHELTER("beside the way in, the entry's grenade not burst yet: keeps out of its blast"),
        SHELTER_HOLD("its side's entry's grenade not burst yet: stays where it is, behind blocks from its blast"),
        ENTRY_CORNER("just through the way in: its gun on the dead corner of its side"),
        ENTRY_HELD("one of its entry killed in there: holds by the way in, its gun on where the shot came from"),
        ENTRY_KILLER("one of its entry killed in there: its gun on where the shot came from"),
        BUNKER("its side's thrower at a bunker's slit: beside it out of its fire, before it to throw a grenade in, back"),
        HATCH("into a building under the ground down a shaft: by the hatch, a grenade down, one at a time down the ladder, holding its foot"),
        ANSWER("a new fight, near or looked at: a burst where it stands, then cover"),
        WALK_FIRE("to cover at a walk, firing: the target near"),
        NO_COVER("no cover found: fights here"),
        NO_COVER_FAR("no cover, far off: lies, fights"),
        NO_COVER_PINNED("no cover, pinned down: lies, fights"),
        ASHORE("swimming with no cover or nothing to do: swims ashore"),
        OFF_LADDER("on a ladder with no cover or nothing to do: off it first, at its top or its foot"),
        CROSS("a river to cross by its staff's order: at the near bank, over by the drill, holding the far bank"),
        RECON("a foe across a river, no order to cross: along the bank, looking for a place to cross"),
        HIDE("hides, then peeks"),
        DRY("no rounds left: hides"),
        RELOAD("reloads in cover"),
        INVESTIGATE("looked out for a noise, saw nothing: creeps to where it came from"),
        BETTER_COVER("in cover a while: a better place found, goes there"),
        FALL_BACK("shaken: falls back to cover farther off, while its squad covers it"),
        LOW_FIGHT("low cover (or none to peek from): bursts from it"),
        LOW_RELOAD("low cover: reloads, down for a long reload"),
        PEEK_BURST("out to its peek for a burst"),
        BACK_DONE("back in: burst done"),
        BACK_EMPTY("back in: gun empty"),
        BACK_LONG("back in: out too long"),
        LOST_HIDE("lost them: hides, then looks"),
        LOW_HIDE("lost them: waits behind low cover"),
        LOW_LOOK("lost them: looks over low cover"),
        PEEK_LOOK("looks out where they went"),
        BACK_GONE("back in: not where they went"),
        HOLD("watches where they went"),
        HOLD_RUN("to cover, watches where they went"),
        HOLD_RELOAD("reloads, watches where they went"),
        HOLD_KNEEL("no cover: down on a knee, watches where they went"),
        SEARCH("searches round where they went"),
        FOUGHT("a building where a foe it knew of fell: in by the room drill and through its rooms, there may be more"),
        SEARCH_NONE("nothing left to search: watches"),
        FLANK("its squad's flanker: round the side, to cover that sees where they went"),
        SUPPRESS("one of its squad on the move: keeps where they went under fire"),
        BLIND("pinned down behind low cover: fires blind over it"),
        THROW("throws a grenade where they went out of sight"),
        GRENADE("a grenade near: runs from where it bursts"),
        MARKSMAN("marksman: to its perch, single shots from afar"),
        GRENADIER("grenadier: a 40 mm shell lobbed at them"),
        MEDIC("medic: to one hurt, or treating them"),
        WOUNDED("hurt: to cover, a medic to come"),
        ORDER("its side's order: to an area where they are, looks through it");

        final String label;

        Why(String label) {
            this.label = label;
        }
    }

}
