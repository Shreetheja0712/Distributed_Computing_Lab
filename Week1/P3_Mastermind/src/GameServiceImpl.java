package Week1.Mastermind.src;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.*;

public class GameServiceImpl extends UnicastRemoteObject
        implements GameService {

    // Secret code
    private String secretCode;

    // Game status
    private String status = "READY";

    // Winner
    private String winner = null;

    // Guess count
    private int guessCount = 0;

    // Registered players
    private Map<String, String> players = new HashMap<>();

    // Computational workers
    private WorkerService worker1;
    private WorkerService worker2;

    // Executor for parallel evaluation
    private ExecutorService executor =
            Executors.newFixedThreadPool(4);

    // Worker timeout
    private static final int TIMEOUT = 3;

    // Constructor
    public GameServiceImpl(
            WorkerService worker1,
            WorkerService worker2
    ) throws RemoteException {

        super();

        this.worker1 = worker1;
        this.worker2 = worker2;

        generateSecretCode();
    }

    // Generate random four-digit code
    private void generateSecretCode() {

        Random random = new Random();

        secretCode = String.format(
                "%04d",
                random.nextInt(10000)
        );

        System.out.println("Secret code generated.");
    }

    // 1. Register Player
    @Override
    public synchronized String registerPlayer(String name)
            throws RemoteException {

        if (status.equals("WON")) {
            return "ERROR: Game has already ended";
        }

        if (name == null || name.trim().isEmpty()) {
            return "ERROR: Invalid name";
        }

        String playerId = UUID.randomUUID().toString();

        players.put(playerId, name.trim());

        System.out.println(name + " joined the game.");

        return playerId;
    }

    // 2. Submit Guess
    @Override
    public synchronized String submitGuess(
            String playerId,
            String guess
    ) throws RemoteException {

        // Check player
        if (playerId == null || !players.containsKey(playerId)) {

            return "Invalid player";
        }

        // Check game status
        if (status.equals("WON")) {

            return "Game has already ended";
        }

        // Validate guess
        if (guess == null || !guess.matches("[0-9]{4}")) {

            return "Enter exactly four digits";
        }

        status = "EVALUATING";

        System.out.println(
                players.get(playerId) +
                " submitted guess: " + guess
        );

        try {

            // Send tasks to both workers simultaneously
            Future<int[]> future1 = executor.submit(
                    () -> evaluateWithRetry(
                            worker1, 0, 2
                    )
            );

            Future<int[]> future2 = executor.submit(
                    () -> evaluateWithRetry(
                            worker2, 2, 4
                    )
            );

            // Wait for worker responses
            int[] result1 = future1.get(
                    TIMEOUT * 2L + 1,
                    TimeUnit.SECONDS
            );

            int[] result2 = future2.get(
                    TIMEOUT * 2L + 1,
                    TimeUnit.SECONDS
            );

            // Aggregate results
            int correctPositions =
                    result1[0] + result2[0];

            int[] secretFrequency = new int[10];

            int[] guessFrequency = new int[10];

            for (int i = 0; i < 10; i++) {

                secretFrequency[i] =
                        result1[1 + i] + result2[1 + i];

                guessFrequency[i] =
                        result1[11 + i] + result2[11 + i];
            }

            // Calculate total common digits
            int commonDigits = 0;

            for (int i = 0; i < 10; i++) {

                commonDigits += Math.min(
                        secretFrequency[i],
                        guessFrequency[i]
                );
            }

            // Calculate incorrect-position matches
            int wrongPositions =
                    commonDigits - correctPositions;

            guessCount++;

            status = "READY";

            System.out.println(
                    "Correct positions: " + correctPositions
            );

            System.out.println(
                    "Wrong positions: " + wrongPositions
            );

            // Check winning condition
            if (correctPositions == 4) {

                winner = players.get(playerId);

                status = "WON";

                return "Congratulations! You cracked the code!\n"
                        + "You are the winner!";
            }

            return "Correct positions: " + correctPositions
                    + "\nCorrect digits in wrong positions: "
                    + wrongPositions;

        } catch (Exception e) {

            status = "READY";

            System.out.println(
                    "Worker evaluation failed: " + e
            );

            return "ERROR: Incomplete worker responses. "
                    + "Guess was not counted. Please retry.";
        }
    }

    // 3. Evaluate with retry
    private int[] evaluateWithRetry(
            WorkerService worker,
            int start,
            int end
    ) throws Exception {

        Exception lastException = null;

        // Initial attempt + one retry
        for (int attempt = 0; attempt < 2; attempt++) {

            Future<int[]> future = executor.submit(
                    () -> worker.evaluate(
                            secretCode,
                            currentGuess,
                            start,
                            end
                    )
            );

            try {

                return future.get(
                        TIMEOUT,
                        TimeUnit.SECONDS
                );

            } catch (Exception e) {

                future.cancel(true);

                lastException = e;
            }
        }

        throw lastException;
    }

    // Current guess used by worker tasks
    private String currentGuess;

    // 4. Get Game Status
    @Override
    public synchronized String getStatus()
            throws RemoteException {

        return status;
    }

    // 5. Get Guess Count
    @Override
    public synchronized int getGuessCount()
            throws RemoteException {

        return guessCount;
    }

    // 6. Get Winner
    @Override
    public synchronized String getWinner()
            throws RemoteException {

        return winner == null ? "No winner yet" : winner;
    }
}
