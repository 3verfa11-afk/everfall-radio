package ru.everfall.radio;

/** Radio block mode, as on MineShield: it either broadcasts or listens, never both. */
public enum RadioMode {
    BROADCAST("вещание"),
    LISTEN("прослушивание");

    private final String display;

    RadioMode(String display) {
        this.display = display;
    }

    public String display() {
        return display;
    }

    public RadioMode toggled() {
        return this == BROADCAST ? LISTEN : BROADCAST;
    }
}
