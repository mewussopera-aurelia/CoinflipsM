package me.aurelia.cf;

import java.util.UUID;

public class Bet {
    public final UUID id = UUID.randomUUID();
    public final UUID owner;
    public final String ownerName;
    public final double amount;
    public final String side; // YAZI veya TURA

    public Bet(UUID owner, String ownerName, double amount, String side) {
        this.owner = owner;
        this.ownerName = ownerName;
        this.amount = amount;
        this.side = side;
    }

    public String otherSide() {
        return side.equals("YAZI") ? "TURA" : "YAZI";
    }
}
