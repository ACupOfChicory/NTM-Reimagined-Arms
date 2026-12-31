package acup.ntmarms.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What is wrong in a settings file, told once: only what those who may put it right have not heard yet. */
public final class SettingsNews {
    private final SettingsStore store;
    private List<SettingsProblem> told = Collections.emptyList();

    public SettingsNews(SettingsStore store) {
        this.store = store;
    }

    /** nobody has heard of anything */
    public void forget() {
        told = Collections.emptyList();
    }

    /** all there is now is known */
    public void heard() {
        told = store.problems();
    }

    /** what is new since it was last asked; counts as told from now on */
    public List<SettingsProblem> next() {
        List<SettingsProblem> now = store.problems();
        if (now.equals(told)) return Collections.emptyList();
        List<SettingsProblem> news = new ArrayList<>(now);
        news.removeAll(told);
        told = now;
        return news;
    }
}
