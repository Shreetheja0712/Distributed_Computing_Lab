package Week1.Mastermind.src;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class GameServer {

    public static void main(String[] args) {

        try {

            // Start RMI Registry
            Registry registry =
                    LocateRegistry.createRegistry(1099);

            // Create computational workers
            WorkerService worker1 =
                    new WorkerServiceImpl();

            WorkerService worker2 =
                    new WorkerServiceImpl();

            // Register workers
            registry.rebind("Worker1", worker1);

            registry.rebind("Worker2", worker2);

            // Create game service
            GameService gameService =
                    new GameServiceImpl(
                            worker1,
                            worker2
                    );

            // Register game service
            registry.rebind(
                    "GameService",
                    gameService
            );

            System.out.println(
                    "Mastermind Server Started!"
            );

            System.out.println(
                    "Worker 1 registered: Positions 1-2"
            );

            System.out.println(
                    "Worker 2 registered: Positions 3-4"
            );

            System.out.println(
                    "Waiting for players..."
            );

        } catch (Exception e) {

            System.out.println(
                    "Server Error: " + e
            );

            e.printStackTrace();
        }
    }
}
