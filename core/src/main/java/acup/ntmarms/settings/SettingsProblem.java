package acup.ntmarms.settings;

import org.jspecify.annotations.Nullable;

/**
 * What a settings file has that the mod does not take: said in the log and in the chat, in words that tell where it is
 * and what to write. {@code line} 0: no line of its own.
 */
public record SettingsProblem(Kind kind, String file, int line, String key, String found, String expected, String used) {
    public enum Kind {
        /** a value the setting does not have: the default counts */
        VALUE("value"),
        /** no such setting; {@code expected} the one it may have meant, or empty */
        UNKNOWN("unknown"),
        /** a line that is no "key = value" */
        LINE("line"),
        /** the file does not open or is not written: {@code found} why */
        FILE("file"),
        /** settings of an old file that are not settings any more: {@code found} how many, {@code expected} where they are named */
        LEFT("left");

        /** the end of its language key: ntmarms.settings.problem.(id) */
        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    static SettingsProblem value(String file, int line, Setting s, String text) {
        return new SettingsProblem(Kind.VALUE, file, line, s.id, text, s.expected(), s.def);
    }

    static SettingsProblem unknown(String file, int line, String key, @Nullable String meant) {
        return new SettingsProblem(Kind.UNKNOWN, file, line, key, "", meant == null ? "" : meant, "");
    }

    /** the file did not take the setting's new value */
    static SettingsProblem unwritten(String file, Setting s, Exception why) {
        return new SettingsProblem(Kind.FILE, file, 0, s.id, String.valueOf(why), "", "");
    }

    /** what a sentence of it is made of, in the order of the language keys' %1$s, %2$s... */
    public Object[] args() {
        return new Object[] {file, line, key, found, expected, used};
    }

    /** the language key; a meant setting makes another sentence */
    public String langKey() {
        return "ntmarms.settings.problem." + kind.id + (kind == Kind.UNKNOWN && !expected.isEmpty() ? ".meant" : "");
    }

    /** the log's sentence */
    public String text() {
        switch (kind) {
            case VALUE: return file + ", line " + line + ", " + key + ": \"" + found + "\" does not fit. Expected: " + expected + ". The default counts: " + used + ".";
            case UNKNOWN: return file + ", line " + line + ": there is no setting " + key + "." + (expected.isEmpty() ? "" : " Did you mean " + expected + "?");
            case LINE: return file + ", line " + line + ": \"" + found + "\" is not a setting. Expected: name = value.";
            case FILE: return file + ": could not be read or written (" + found + "). What the mod last knew counts.";
            default: return file + ": " + found + " old settings are fixed in the mod now and do not count any more. They are named in " + expected + ".";
        }
    }
}
