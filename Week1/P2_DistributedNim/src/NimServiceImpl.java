import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;
import java.util.concurrent.*;

public class NimServiceImpl extends UnicastRemoteObject
        implements NimService {

    private static final int MAX_PLAYERS = 4;
    
    private static final int TURN_TIMEOUT = 30;

    private int[] piles = {3, 4, 5};

    private String[] playerIds = new String[MAX_PLAYERS];
    private String[] playerNames = new String[MAX_PLAYERS];

    private boolean[] active = new boolean[MAX_PLAYERS];

    private int playerCount = 0;

    private int currentPlayerIndex = 0;

    // Game information
    private String status = "WAITING";
    private String winner = null;

    // Timeout management
    private long deadline;

    private long turnVersion = 0;

    private ScheduledExecutorService scheduler;

    // Constructor
    public NimServiceImpl() throws RemoteException {

        super();

        scheduler = Executors.newSingleThreadScheduledExecutor();
    }

    // 1. Register Player
    public synchronized String registerPlayer(String name)
            throws RemoteException {

        if (status.equals("IN_PROGRESS") ||
            status.equals("FINISHED")) {

            return "ERROR: Game has already started";
        }

        if (name == null || name.trim().isEmpty()) {

            return "ERROR: Invalid player name";
        }

        if (playerCount >= MAX_PLAYERS) {

            return "ERROR: Maximum players reached";
        }

        // Generate unique player ID
        String playerId = UUID.randomUUID().toString();

        playerIds[playerCount] = playerId;
        playerNames[playerCount] = name.trim();

        active[playerCount] = true;

        playerCount++;

        System.out.println(name + " joined the game");

        return playerId;
    }

    // 2. Start Game
    public synchronized String startGame(String playerId)
            throws RemoteException {

        if (!isRegistered(playerId)) {

            return "ERROR: Invalid player";
        }

        if (!status.equals("WAITING")) {

            return "Game already started";
        }

        if (playerCount < 2) {

            return "At least two players are required";
        }

        status = "IN_PROGRESS";

        currentPlayerIndex = 0;

        startTurnTimer();

        System.out.println("Game Started!");

        return "Game started successfully!";
    }

    // 3. Get Player
    public synchronized String getPlayer(String playerId)
            throws RemoteException {

        for (int i = 0; i < playerCount; i++) {

            if (playerId != null &&
                playerId.equals(playerIds[i])) {

                return playerNames[i];
            }
        }

        return "Invalid Player";
    }

    // 4. Get Piles
    public synchronized int[] getPiles()
            throws RemoteException {

        return piles.clone();
    }

    // 5. Get Status
    public synchronized String getStatus()
            throws RemoteException {

        return status;
    }

    // 6. Get Current Player
    public synchronized String getCurrentPlayer()
            throws RemoteException {

        if (!status.equals("IN_PROGRESS")) {

            return "NONE";
        }

        return playerNames[currentPlayerIndex];
    }

    // 7. Make Move
    public synchronized String makeMove(
            String playerId,
            int pileIndex,
            int count
    ) throws RemoteException {

        // Check game status
        if (!status.equals("IN_PROGRESS")) {

            return "Game is not in progress";
        }

        // Check player identity
        if (!isRegistered(playerId)) {

            return "Invalid player";
        }

        int playerIndex = findPlayer(playerId);

        // Check whether player is active
        if (!active[playerIndex]) {

            return "You are no longer active in this game";
        }

        // Check turn
        if (playerIndex != currentPlayerIndex) {

            return "Not your turn";
        }

        // Check pile index
        if (pileIndex < 0 || pileIndex >= piles.length) {

            return "Invalid pile";
        }

        // Check removal count
        if (count <= 0) {

            return "You must remove at least one object";
        }

        // Check available objects
        if (count > piles[pileIndex]) {

            return "Not enough objects in this pile";
        }

        // Update pile
        piles[pileIndex] -= count;

        System.out.println(
            playerNames[playerIndex] +
            " removed " + count +
            " objects from pile " + (pileIndex + 1)
        );

        // Check winning condition
        if (allPilesEmpty()) {

            winner = playerNames[playerIndex];

            status = "FINISHED";

            turnVersion++;

            System.out.println("Winner: " + winner);

            return "Congratulations! You won!";
        }

        // Move to next active player
        moveToNextPlayer();

        // Start next player's timer
        startTurnTimer();

        return "Move successful";
    }

    // 8. Get Remaining Time
    public synchronized int getTimeRemaining()
            throws RemoteException {

        if (!status.equals("IN_PROGRESS")) {

            return 0;
        }

        long remaining = deadline - System.currentTimeMillis();

        return (int) Math.max(
            0,
            (remaining + 999) / 1000
        );
    }

    // 9. Get Winner
    public synchronized String getWinner()
            throws RemoteException {

        return winner == null ? "No winner yet" : winner;
    }

    // 10. Get Player Count
    public synchronized int getPlayerCount()
            throws RemoteException {

        return playerCount;
    }

    // Find player index
    private int findPlayer(String playerId) {

        if (playerId == null) {
            return -1;
        }

        for (int i = 0; i < playerCount; i++) {

            if (playerId.equals(playerIds[i])) {

                return i;
            }
        }

        return -1;
    }

    // Check registration
    private boolean isRegistered(String playerId) {

        return findPlayer(playerId) != -1;
    }

    // Check whether all piles are empty
    private boolean allPilesEmpty() {

        for (int pile : piles) {

            if (pile > 0) {

                return false;
            }
        }

        return true;
    }

    // Move to next active player
    private void moveToNextPlayer() {

        for (int i = 0; i < playerCount; i++) {

            currentPlayerIndex =
                (currentPlayerIndex + 1) % playerCount;

            if (active[currentPlayerIndex]) {

                return;
            }
        }
    }

    // Start timeout for current player
    private void startTurnTimer() {

        turnVersion++;

        long currentVersion = turnVersion;

        deadline = System.currentTimeMillis()
                + TURN_TIMEOUT * 1000L;

        scheduler.schedule(
            () -> handleTimeout(currentVersion),
            TURN_TIMEOUT,
            TimeUnit.SECONDS
        );
    }

    // Handle timeout
    private synchronized void handleTimeout(long version) {

        // Ignore outdated timeout tasks
        if (!status.equals("IN_PROGRESS") ||
            version != turnVersion) {

            return;
        }

        int timedOutPlayer = currentPlayerIndex;

        System.out.println(
            "Timeout: " +
            playerNames[timedOutPlayer]
        );

        // Remove unresponsive player
        active[timedOutPlayer] = false;

        System.out.println(
            playerNames[timedOutPlayer] +
            " has been removed from the game"
        );

        // Count remaining active players
        int activeCount = 0;
        int lastActivePlayer = -1;

        for (int i = 0; i < playerCount; i++) {

            if (active[i]) {

                activeCount++;

                lastActivePlayer = i;
            }
        }

        // Only one player remains
        if (activeCount <= 1) {

            status = "FINISHED";

            if (activeCount == 1) {

                winner = playerNames[lastActivePlayer];

            } else {

                winner = "No winner";
            }

            turnVersion++;

            System.out.println("Winner: " + winner);

            return;
        }

        // Move to next active player
        moveToNextPlayer();

        // Start next player's timer
        startTurnTimer();
    }
}