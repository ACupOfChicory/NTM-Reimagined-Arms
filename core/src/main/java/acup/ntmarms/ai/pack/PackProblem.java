package acup.ntmarms.ai.pack;

/**
 * Something wrong in a modpack author's file: which file, where in it, what was expected. An error drops that record
 * alone; a warning keeps it (an unknown field: most likely a typo).
 *
 * @param file  the file as the author finds it
 * @param at    the field's path in it (members[1].count), empty for the file as a whole
 * @param error whether the record is dropped
 */
public record PackProblem(String file, String at, boolean error, String message) {
    @Override
    public String toString() {
        return (error ? "error: " : "warning: ") + file + (at.isEmpty() ? "" : ", " + at) + ": " + message;
    }
}
