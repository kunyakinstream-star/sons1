package ru.sonsofpervouralsk;

/** Четыре роли мода. */
public enum Role {
    IVAN(0, "Иван", "Истопник", "Только он топит печь. Угольки -> куча угля."),
    KRANCH(1, "Кранч", "Бармен", "Шейкер: 3 предмета -> Кранский напиток."),
    GOSHAN(2, "Гошан", "Снабженец", "Раз в 2 мин: 2 сигареты и 2 чипсов."),
    EGASH(3, "Егаш", "Поэт", "Раз в 5 мин читает стих: давление -> норма.");

    public final int id;
    public final String title;
    public final String profession;
    public final String blurb;

    Role(int id, String title, String profession, String blurb) {
        this.id = id;
        this.title = title;
        this.profession = profession;
        this.blurb = blurb;
    }

    public static Role byId(int id) {
        for (Role r : values()) {
            if (r.id == id) return r;
        }
        return null;
    }
}
