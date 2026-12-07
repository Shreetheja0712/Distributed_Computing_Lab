package Week1.TreasureHunt.src;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class GameServer {

    public static void main(String[] args) {

        try {

            // Start RMI Registry
            Registry registry =
                    LocateRegistry.createRegistry(1099);

            // Create game service
            GameService service =
                    new GameServiceImpl();

            // Register service
            registry.rebind("TreasureHunt", service);

            System.out.println(
                    "Treasure Hunt Server Started!"
            );

            System.out.println(
                    "Waiting for explorers..."
            );

        } catch (Exception e) {

            System.out.println(
                    "Server Error: " + e
            );

            e.printStackTrace();
        }
    }
}
