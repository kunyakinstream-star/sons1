package ru.sonsofpervouralsk;

/** Все числа баланса в одном месте. Крутите на здоровье. */
public final class Balance {
    private Balance() {}

    // ---- Опьянение (шкала "Трезвость": 0..100, чем больше - тем пьянее) ----
    public static final float DRUNK_VODKA = 22f;      // Берёзка
    public static final float DRUNK_WINE = 15f;       // Мускат
    public static final float DRUNK_BEER = 8f;        // Наше Пиво
    public static final float DRUNK_CIGARETTE = 4f;
    public static final float DRUNK_DECAY_PER_SEC = 0.2f;
    public static final float DRUNK_WAKE = 35f;       // сколько остаётся после пробуждения

    public static final float STAGE_WOBBLE = 20f;     // начинает плыть экран
    public static final float STAGE_VOMIT = 60f;      // тошнит + белочка
    public static final float STAGE_SLEEPY = 80f;     // клонит в сон

    public static final int SLEEP_TICKS = 1800;       // 90 секунд
    public static final int SMOKE_TICKS = 1200;       // 60 секунд "дымного" усиления
    public static final float SMOKE_MULT = 1.35f;

    // ---- Давление (0..100) ----
    public static final double HEAT_RADIUS = 4.0;     // <= 4 блоков: растёт
    public static final double COOL_RADIUS = 5.0;     // >= 5 блоков: падает
    public static final float COOL_PER_SEC = 1.2f;
    /** Скорость роста давления (ед./сек) в точках 0/25/50/75/100. Полное заполнение ~ 6 минут. */
    private static final float[] HEAT_CURVE = {0.086f, 0.172f, 0.401f, 0.802f, 1.489f};

    public static float heatPerSecond(float pressure) {
        float p = Math.max(0f, Math.min(100f, pressure)) / 25f;
        int i = Math.min(3, (int) p);
        float t = p - i;
        return HEAT_CURVE[i] + (HEAT_CURVE[i + 1] - HEAT_CURVE[i]) * t;
    }

    // ---- Способности ----
    public static final int POEM_COOLDOWN_TICKS = 6000;   // 5 минут
    public static final int GOSHAN_PERIOD_TICKS = 2400;   // 2 минуты
    public static final int EMBER_PERIOD_SEC = 25;        // уголёк раз в N секунд с каждой горящей печи
    public static final int EMBERS_PER_PILE = 10;
    public static final int DOOM_TICKS = 60;              // 3 секунды на угольях

    public static final float CHIPS_PRESSURE = 15f;
    public static final float CHIPS_DRUNK = 10f;

    public static final int GAME_OVER_TICKS = 200;        // 10 секунд заморозки после погасшей печи
    public static final int FULL_PLAYERS_FOR_UNIQUE_ROLES = 4;
}
