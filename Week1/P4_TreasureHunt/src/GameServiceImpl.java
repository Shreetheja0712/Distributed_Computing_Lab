package Week1.TreasureHunt.src;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.*;

public class GameServiceImpl extends UnicastRemoteObject
        implements GameService {

    // Grid configuration
    private static final int SIZE = 5;

    private static final int MAX_EXPLORERS = 3;

    private static final int MOVE_COST = 1;

    private static final int TREASURE_REWARD = 30;

    private static final int TRAP_PENALTY = 20;

    private static final long DISCONNECT_TIMEOUT = 15000;

    // Global environment
    private char[][] grid = {
        {'.', '.', '#', '.', '$'},
        {'.', 'T', '.', '.', '.'},
        {'.', '.', '#', '$', '.'},
        {'T', '.', '.', '.', '.'},
        {'.', '$', '.', '#', '.'}
    };

    // Track discovered cells
    private boolean[][] discovered = new boolean[SIZE][SIZE];

    // Explorer collection
    private Map<String, Explorer> explorers = new HashMap<>();

    // Starting positions
    private int[][] startingPositions = {
        {0, 0},
        {4, 4},
        {0, 3}
    };

    // Mission information
    private String status = "WAITING";

    private int remainingTreasures = 3;

    // Background scheduler
    private ScheduledExecutorService scheduler;

    // Constructor
    public GameServiceImpl() throws RemoteException {

        super();

        scheduler = Executors.newSingleThreadScheduledExecutor();

        // Check disconnected explorers every 5 seconds
        scheduler.scheduleAtFixedRate(
            this::checkDisconnections,
            5,
            5,
            TimeUnit.SECONDS
        );
    }

    // 1. Register Explorer
    @Override
    public synchronized String registerExplorer(String name)
            throws RemoteException {

        if (status.equals("COMPLETED") ||
            status.equals("FAILED")) {

            return "Mission has ended";
        }

        if (name == null || name.trim().isEmpty()) {

            return "Invalid explorer name";
        }

        if (explorers.size() >= MAX_EXPLORERS) {

            return "Maximum explorers reached";
        }

        // Generate unique ID
        String id = UUID.randomUUID().toString();

        int index = explorers.size();

        int row = startingPositions[index][0];

        int col = startingPositions[index][1];

        // Create explorer
        Explorer explorer = new Explorer(
            id,
            name.trim(),
            row,
            col
        );

        explorers.put(id, explorer);

        // Reveal starting location
        discovered[row][col] = true;

        status = "ACTIVE";

        System.out.println(
            name + " joined at (" + row + "," + col + ")"
        );

        return id;
    }

    // 2. Move Explorer
    @Override
    public synchronized String moveExplorer(
            String explorerId,
            String direction
    ) throws RemoteException {

        Explorer explorer = explorers.get(explorerId);

        // Validate explorer
        if (explorer == null) {

            return "Invalid explorer";
        }

        if (!explorer.connected) {

            return "Explorer is disconnected";
        }

        if (!status.equals("ACTIVE")) {

            return "Mission is not active";
        }

        if (direction == null) {

            return "Invalid direction";
        }

        int newRow = explorer.row;

        int newCol = explorer.col;

        // Calculate destination
        switch (direction.toUpperCase()) {

            case "UP":
                newRow--;
                break;

            case "DOWN":
                newRow++;
                break;

            case "LEFT":
                newCol--;
                break;

            case "RIGHT":
                newCol++;
                break;

            default:
                return "Invalid direction";
        }

        // Check boundaries
        if (newRow < 0 || newRow >= SIZE ||
            newCol < 0 || newCol >= SIZE) {

            return "Cannot move outside the grid";
        }

        // Check obstacle
        if (grid[newRow][newCol] == '#') {

            return "Obstacle encountered";
        }

        // Check explorer occupancy
        for (Explorer other : explorers.values()) {

            if (other.connected &&
                other.id != null &&
                !other.id.equals(explorerId) &&
                other.row == newRow &&
                other.col == newCol) {

                return "Cell already occupied by another explorer";
            }
        }

        // Check resources
        if (explorer.resources < MOVE_COST) {

            return "Insufficient resources";
        }

        // Deduct movement cost
        explorer.resources -= MOVE_COST;

        // Update position
        explorer.row = newRow;

        explorer.col = newCol;

        // Reveal destination
        discovered[newRow][newCol] = true;

        char cell = grid[newRow][newCol];

        String result = "Moved successfully";

        // Treasure discovery
        if (cell == '$') {

            explorer.resources += TREASURE_REWARD;

            explorer.treasuresCollected++;

            remainingTreasures--;

            grid[newRow][newCol] = '.';

            result = "Treasure discovered! +30 resources";
        }

        // Trap discovery
        else if (cell == 'T') {

            explorer.resources -= TRAP_PENALTY;

            grid[newRow][newCol] = '.';

            result = "Trap triggered! -20 resources";
        }

        // Check explorer survival
        if (explorer.resources <= 0) {

            explorer.resources = 0;

            explorer.connected = false;

            result += "\nExplorer exhausted! You are inactive.";
        }

        // Check mission completion
        if (remainingTreasures == 0) {

            status = "COMPLETED";

            result += "\nMISSION COMPLETED!";
        }

        // Check whether all explorers are inactive
        if (status.equals("ACTIVE")) {

            boolean anyActive = false;

            for (Explorer e : explorers.values()) {

                if (e.connected) {

                    anyActive = true;

                    break;
                }
            }

            if (!anyActive) {

                status = "FAILED";
            }
        }

        System.out.println(
            explorer.name +
            " moved to (" + newRow + "," + newCol + ")"
        );

        return result;
    }

    // 3. Get Grid
    @Override
    public synchronized String getGrid()
            throws RemoteException {

        StringBuilder output = new StringBuilder();

        output.append("\n------ TREASURE MAP ------\n");

        for (int i = 0; i < SIZE; i++) {

            for (int j = 0; j < SIZE; j++) {

                String symbol = "?";

                // Display explorers first
                for (Explorer e : explorers.values()) {

                    if (e.connected &&
                        e.row == i &&
                        e.col == j) {

                        symbol = e.name.substring(
                            0,
                            Math.min(2, e.name.length())
                        );

                        break;
                    }
                }

                // Display discovered cells
                if (symbol.equals("?") && discovered[i][j]) {

                    symbol = String.valueOf(grid[i][j]);
                }

                output.append(
                    String.format("%4s", symbol)
                );
            }

            output.append("\n");
        }

        output.append("--------------------------\n");

        return output.toString();
    }

    // 4. Get Explorer Information
    @Override
    public synchronized String getExplorerInfo(String explorerId)
            throws RemoteException {

        Explorer e = explorers.get(explorerId);

        if (e == null) {

            return "Invalid explorer";
        }

        return
            "\nExplorer: " + e.name +
            "\nPosition: (" + e.row + "," + e.col + ")" +
            "\nResources: " + e.resources +
            "\nTreasures Collected: " + e.treasuresCollected +
            "\nConnected: " + e.connected;
    }

    // 5. Get Shared Discoveries
    @Override
    public synchronized String getDiscoveries()
            throws RemoteException {

        StringBuilder result = new StringBuilder();

        result.append("\nSHARED DISCOVERIES\n");

        for (int i = 0; i < SIZE; i++) {

            for (int j = 0; j < SIZE; j++) {

                if (discovered[i][j]) {

                    result.append(
                        "(" + i + "," + j + ") = " +
                        grid[i][j] + "\n"
                    );
                }
            }
        }

        return result.toString();
    }

    // 6. Heartbeat
    @Override
    public synchronized void heartbeat(String explorerId)
            throws RemoteException {

        Explorer e = explorers.get(explorerId);

        if (e != null && e.connected) {

            e.lastHeartbeat = System.currentTimeMillis();
        }
    }

    // 7. Reconnect Explorer
    @Override
    public synchronized String reconnectExplorer(String explorerId)
            throws RemoteException {

        Explorer e = explorers.get(explorerId);

        if (e == null) {

            return "Invalid explorer ID";
        }

        if (status.equals("COMPLETED") ||
            status.equals("FAILED")) {

            return "Mission has ended";
        }

        // Check whether its previous position is occupied
        for (Explorer other : explorers.values()) {

            if (other.connected &&
                !other.id.equals(explorerId) &&
                other.row == e.row &&
                other.col == e.col) {

                return "Previous position is occupied. "
                        + "Cannot reconnect.";
            }
        }

        e.connected = true;

        e.lastHeartbeat = System.currentTimeMillis();

        return "Explorer reconnected successfully";
    }

    // 8. Disconnect Explorer
    @Override
    public synchronized void disconnectExplorer(String explorerId)
            throws RemoteException {

        Explorer e = explorers.get(explorerId);

        if (e != null) {

            e.connected = false;

            System.out.println(
                e.name + " disconnected"
            );

            checkMissionFailure();
        }
    }

    // 9. Get Mission Status
    @Override
    public synchronized String getStatus()
            throws RemoteException {

        return status;
    }

    // 10. Get Remaining Treasures
    @Override
    public synchronized int getRemainingTreasures()
            throws RemoteException {

        return remainingTreasures;
    }

    // Check explorer disconnections
    private synchronized void checkDisconnections() {

        long currentTime = System.currentTimeMillis();

        for (Explorer e : explorers.values()) {

            if (e.connected &&
                currentTime - e.lastHeartbeat > DISCONNECT_TIMEOUT) {

                e.connected = false;

                System.out.println(
                    e.name + " disconnected due to heartbeat timeout"
                );
            }
        }

        checkMissionFailure();
    }

    // Check whether mission has failed
    private void checkMissionFailure() {

        if (!status.equals("ACTIVE")) {

            return;
        }

        boolean anyActive = false;

        for (Explorer e : explorers.values()) {

            if (e.connected) {

                anyActive = true;

                break;
            }
        }

        if (!anyActive) {

            status = "FAILED";

            System.out.println("Mission Failed!");
        }
    }
}
