package ru.sonsofpervouralsk;

/** Серверное состояние игрока (в памяти, не переживает перезапуск сервера). */
public final class PlayerState {
    public Role role;
    /** Игрок явно вышел из игры: не мешает старту раунда и не участвует в механиках. */
    public boolean optedOut;
    public float drunk;
    public float pressure;
    public int smoke;
    public int smokePuffs;
    public int sleep;
    public int vomit;
    public int blink;
    public int abilityCd;
    public int doom = -1;
    public int vomitTimer = 100;
    public int blinkTimer = 300;
    public double stoveDist = Double.MAX_VALUE;
    public boolean wasDead;

    public void resetBars() {
        drunk = 0;
        pressure = 0;
        smoke = 0;
        smokePuffs = 0;
        sleep = 0;
        vomit = 0;
        blink = 0;
        doom = -1;
        stoveDist = Double.MAX_VALUE;
    }

    /** Опьянение с учётом сигарет. */
    public float effectiveDrunk() {
        return Math.min(100f, drunk * (smoke > 0 ? Balance.SMOKE_MULT : 1f));
    }
}
