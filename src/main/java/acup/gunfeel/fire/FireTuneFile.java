package acup.gunfeel.fire;

import java.nio.file.Files;
import java.nio.file.Path;

import net.neoforged.fml.loading.FMLPaths;

import acup.gunfeel.DebugLog;
import acup.gunfeel.fire.FireTune.Row;
import acup.gunfeel.fire.FireTune.Sheet;
import acup.gunfeel.fire.FireTune.Toggle;
import acup.gunfeel.settings.GameSettings;

/**
 * The fire stream's settings by fuel and the fire's LOD by kind, as the owner's sliders (FireTuneScreen, F10, in the dev
 * runs only) set them: the rows and switches, the values they start from, and config/ntmgunfeel-fire-tune.txt, read at
 * the client's start when it is there, in a developer's game only (GameSettings.oldFiles): a player's fire is as the
 * code and the quality have it.
 */
final class FireTuneFile {
    private FireTuneFile() {
    }

    static final String FILE = GameSettings.FIRE_TUNE;
    static final int[] FUELS = {FireStreamDrops.DIESEL, FireStreamDrops.GAS, FireStreamDrops.NAPALM, FireStreamDrops.BALEFIRE};
    static final String[] NAMES = {"Дизель", "Газ", "Напалм", "Balefire"};

    // (the tongues' three, X2227's, are gone: on the stand 11-23 at their least and most neither the drops nor the frames
    // changed past a frame's own chance; they stay X2223's)
    // (12-03, the owner: «чтобы больше точности в настройки было»: steps a fifth of X2235's, a tenth more with Shift)
    static final Row[] ROWS = {
            new Row("width", "Ширина у дула: %s бл", FireStreamDrops.TUNE_WIDTH, 0, 1.5, 0.01,
                    "Струя: ширина у самого дула. Струя такой ширины с дула и дальше (раскрытие прибавляется к ней): 0 — тонкая нить, как в X2223."),
            new Row("open_from", "Раскрывается с %s бл", FireStreamDrops.TUNE_OPEN_FROM, 0, 10, 0.05,
                    "Струя: где начинает раскрываться. До этого расстояния от дула она почти не шире, чем у дула; дальше расширяется. Ширина на другом расстоянии к этому не привязана."),
            new Row("open", "Раскрытие: ×%s", FireStreamDrops.TUNE_OPEN, 0, 5, 0.01,
                    "Струя: насколько широко раскрывается после начала. 1 — как в X2223, 0 — не раскрывается совсем, 2 — вдвое шире на том же расстоянии."),
            // the looks (11-23 ~20:55, FireMuzzleLook; the shell along the stream 12-03), their switches (TOGGLES) above them
            new Row("shell_r", "Толщина: %s бл", FireMuzzleLook.SHELL_R, 0, 1.5, 0.01,
                    "Оболочка: огненная оболочка вокруг струи — бело-жёлтый стержень внутри, рваный оранжево-красный огонь вокруг. Число — на сколько огонь отходит от струи в блоке от дула."),
            new Row("shell_len", "Длина: %s бл", FireMuzzleLook.SHELL_LEN, 0.5, FireMuzzleLook.LEN_ALL, 0.1,
                    "Оболочка: на сколько блоков от дула она тянется. До упора вправо — вся струя.", "Длина: вся струя"),
            new Row("shell_grow", "Рост: +%s бл/бл", FireMuzzleLook.SHELL_GROW, 0, 0.5, 0.01,
                    "Оболочка: насколько толще становится с каждым блоком от дула (после первого). 0 — одной толщины по всей длине."),
            new Row("shell_fade", "Затухание: %s", FireMuzzleLook.SHELL_FADE, 0, 1, 0.01,
                    "Оболочка: какая доля её длины к концу (и жизни каждой капли) гаснет плавно. 0 — обрывается резко, 1 — гаснет от самого дула."),
            new Row("shell_cubes", "Плотность: %s", FireMuzzleLook.SHELL_CUBES, 0, 40, 1,
                    "Оболочка: кубиков вокруг каждой капли струи. Больше — гуще огонь, но тяжелее для FPS."),
            new Row("shell_size", "Размер кубиков: ×%s", FireMuzzleLook.SHELL_SIZE, 0.1, 2, 0.01,
                    "Оболочка: размер её кубиков, рваных языков у дула и оторванных кусков. 1 — кубик 1/16 блока, как было; меньше — тоньше огонь."),
            new Row("chaos", "Хаос: %s", FireMuzzleLook.CHAOS, 0, 1, 0.01,
                    "Края: кубики разного размера (по два и три в стороне), оболочка выпячивается. Число — сколько этого."),
            new Row("tear", "Отрыв: %s /с", FireMuzzleLook.TEAR, 0, 6, 0.05,
                    "Края: сколько раз в секунду от каждого кубика оболочки отрывается кусок и улетает в сторону. 0 — не отрываются."),
            new Row("flicker", "Мерцание: %s", FireMuzzleLook.FLICKER, 0, 1, 0.01,
                    "Цвет: яркость мерцает каждый тик. Число — насколько сильно (0 — ровно)."),
            new Row("core", "Стержень: %s", FireMuzzleLook.CORE, 0, 0.95, 0.01,
                    "Цвет: цвет середины струи у дула и внутри оболочки. 0 — белый, 0.3 — оранжевый, 0.7 — тёмно-красный."),
            new Row("edge", "Край: %s", FireMuzzleLook.EDGE, 0, 0.95, 0.01,
                    "Цвет: цвет наружного края оболочки. 0 — белый, 0.3 — оранжевый, 0.7 — тёмно-красный."),
    };
    /** The stream's own (the first three rows); the looks' rows after them. */
    static final int STREAM_ROWS = 3;

    static final Toggle[] TOGGLES = {
            new Toggle("shell", "Оболочка", FireMuzzleLook.SHELL),
            new Toggle("colour", "Цвет", FireMuzzleLook.COLOUR),
            new Toggle("ragged", "Края", FireMuzzleLook.RAGGED),
    };
    // the second page (12-03, the owner: «пусть добавит разных партиклов амбиентных»): what flies off the stream (FireAmbient)
    static final Row[] PARTICLE_ROWS = {
            new Row("sparks_n", "Искры: ×%s", FireAmbient.SPARKS_N, 0, 5, 0.01,
                    "Искры: одиночные бело-жёлтые кубики, быстро вылетают из струи вверх и в стороны и гаснут за доли секунды. Число — сколько (1 — обычно)."),
            new Row("embers_n", "Угольки: ×%s", FireAmbient.EMBERS_N, 0, 5, 0.01,
                    "Угольки: оранжевые кубики медленно поднимаются над струёй и темнеют секунду-две. Число — сколько."),
            new Row("smoke_n", "Дым: ×%s", FireAmbient.SMOKE_N, 0, 5, 0.01,
                    "Дым: дым игры поднимается над струёй (у дизеля и напалма густой). Число — сколько."),
            new Row("drips_n", "Капли: ×%s", FireAmbient.DRIPS_N, 0, 5, 0.01,
                    "Капли: горящие капли топлива падают из струи и горят там, где упали. Число — сколько."),
    };
    static final Toggle[] PARTICLE_TOGGLES = {
            new Toggle("sparks", "Искры", FireAmbient.SPARKS),
            new Toggle("embers", "Угольки", FireAmbient.EMBERS),
            new Toggle("smoke", "Дым", FireAmbient.SMOKE),
            new Toggle("drips", "Капли", FireAmbient.DRIPS),
    };

    // the third page (12-04, the owner: «вводим постепенные красивые LOD для всего огня»): the far fire's cubes bigger
    // and fewer, by the fire's kind (FireLod), its tabs the kinds; in the file a line each, «LOD <kind>: ...»
    static final Row[] LOD_ROWS = {
            new Row("start", "Начало: %s бл", FireLod.START, 2, 96, 1,
                    "LOD: с какого расстояния от глаза кубики начинают расти (середина первого перехода к вдвое большим)."),
            new Row("step", "Шаг: %s бл", FireLod.STEP, 2, 96, 1,
                    "LOD: через сколько блоков после начала следующий рост (втрое больше кубики, потом вчетверо)."),
            new Row("band", "Переход: %s бл", FireLod.BAND, 0.5, 48, 0.5,
                    "LOD: на скольких блоках кубики растут плавно. Больше — переход незаметнее. Каждый кубик держит размер, с которым родился, так что огонь меняется постепенно, пока горит."),
            new Row("max", "Крупнее до: ×%s", FireLod.MAX, 1, 4, 0.1,
                    "LOD: самые большие кубики вдали (в кубиках 1/16 по стороне). Их во столько² раз меньше, на экране огонь той же площади. 1 — без LOD."),
    };
    static final Toggle[] LOD_TOGGLES = {new Toggle("on", "LOD", FireLod.ON)};
    static final double[][] FIRST_LOD = new double[LOD_ROWS.length + 1][];
    static {
        for (int r = 0; r < LOD_ROWS.length; r++) FIRST_LOD[r] = LOD_ROWS[r].values().clone();
        FIRST_LOD[LOD_ROWS.length] = FireLod.ON.clone();
    }
    /** Both pages' settings and switches (the file, «Сбросить»). */
    static final Row[] ALL_ROWS = java.util.stream.Stream.concat(java.util.Arrays.stream(ROWS), java.util.Arrays.stream(PARTICLE_ROWS)).toArray(Row[]::new);
    static final Toggle[] ALL_TOGGLES = java.util.stream.Stream.concat(java.util.Arrays.stream(TOGGLES), java.util.Arrays.stream(PARTICLE_TOGGLES)).toArray(Toggle[]::new);

    static final double[][] FIRST_ON = new double[ALL_TOGGLES.length][];
    static {
        for (int t = 0; t < ALL_TOGGLES.length; t++) FIRST_ON[t] = ALL_TOGGLES[t].values().clone();
    }
    // X2223's, for «Сбросить» (FIRST: the first page's, in ROWS' order; FIRST_ALL: every row's, in ALL_ROWS')
    static final double[][] FIRST_ALL = new double[ALL_ROWS.length][];
    static {
        for (int r = 0; r < ALL_ROWS.length; r++) FIRST_ALL[r] = ALL_ROWS[r].values().clone();
    }
    static final double[][] FIRST = java.util.Arrays.copyOf(FIRST_ALL, ROWS.length);

    // the file's lines: a fuel's (its settings, then its switches), a fire's kind's LOD («LOD <kind>:», its switch first)
    static final Sheet FUEL_LINES = new Sheet("", NAMES, FUELS, ALL_ROWS, ALL_TOGGLES);
    static final Sheet LOD_LINES = new Sheet("LOD ", FireLod.NAMES, java.util.stream.IntStream.range(0, FireLod.NAMES.length).toArray(), LOD_ROWS, LOD_TOGGLES);

    static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    /** The owner's values, if he set any (at the client's start). */
    static void load() {
        if (!GameSettings.oldFiles()) return;
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            FireTune.read(Files.readAllLines(f), new Sheet[] {LOD_LINES, FUEL_LINES}, kv -> DebugLog.LOGGER.error("[fire-tune] not a number, left as it was: {}", kv));
            DebugLog.LOGGER.info("[fire-tune] read {}: {}", f, String.join(" | ", Files.readAllLines(f)));
        } catch (Exception e) {
            // a broken file: X2223's values (and said: 11-23 the owner's file was not known to be read or kept)
            DebugLog.LOGGER.error("[fire-tune] not read: {}", file(), e);
        }
    }
}
