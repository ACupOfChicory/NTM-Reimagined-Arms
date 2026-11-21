package acup.gunfeel.host;

/** The version's view of a level's entities (26.2: LevelEntities), one a level as core keeps it */
public interface EntityViews {
    EntityView of(Object level);

    EntityViews MISSING = level -> {
        throw new UnsupportedOperationException("no EntityView here");
    };
}
