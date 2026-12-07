package Week1.TreasureHunt.src;

public class Explorer {

    String id;

    String name;

    int row;

    int col;

    int resources;

    int treasuresCollected;

    boolean connected;

    long lastHeartbeat;

    public Explorer(String id, String name, int row, int col) {

        this.id = id;

        this.name = name;

        this.row = row;

        this.col = col;

        this.resources = 100;

        this.treasuresCollected = 0;

        this.connected = true;

        this.lastHeartbeat = System.currentTimeMillis();
    }
}
