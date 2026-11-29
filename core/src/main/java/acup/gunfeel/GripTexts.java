package acup.gunfeel;

public final class GripTexts {
    private GripTexts() {}
    public static String describe(String gun, String key) {
        String own = Grips.own(gun, key), shipped = Grips.shipped(gun, key);
        String global = Config.globalValue(key), code = Config.codeValue(key);
        String now, from, inherited = own == null && Grips.inherited(gun, key) ? Grips.gunValue(gun, key) : null;
        if (own != null && !own.isEmpty()) {
            now = own;
            from = "твоя настройка этой пушки";
        } else if (inherited != null) {
            now = inherited;
            from = "как у " + Grips.inheritsFrom(gun);
        } else if (shipped != null && own == null) {
            now = shipped;
            from = "по умолчанию для этой пушки в моде";
        } else {
            now = global;
            from = global != null && !global.equals(code) ? "твоя общая настройка" : "общее по умолчанию";
        }
        StringBuilder out = new StringBuilder(key).append(" (").append(gun).append(")\n");
        out.append("  сейчас: ").append(show(now)).append("  — ").append(from).append('\n');
        out.append("  по умолчанию для этой пушки: ").append(shipped != null ? shipped : "нет, берётся общее").append('\n');
        out.append("  общее по умолчанию: ").append(show(code));
        if (global != null && !global.equals(code)) out.append(" (у тебя в общем конфиге: ").append(show(global)).append(')');
        return out.toString();
    }

    private static String show(String v) {
        return v == null ? "?" : v.isEmpty() ? "(пусто)" : v;
    }

    public static String settings(String gun, java.util.Map<String, String> own) {
        return gun + (own.isEmpty() ? ": своих настроек нет, всё из общего конфига"
                : ": " + own.toString().replaceAll("[{}]", ""));
    }
}
