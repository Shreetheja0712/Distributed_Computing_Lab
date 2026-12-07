package Week1.TreasureHunt.src;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;
import java.util.concurrent.*;

public class GameClient {

    public static void main(String[] args) {

        ScheduledExecutorService heartbeatScheduler =
                Executors.newSingleThreadScheduledExecutor();

        try {

            Scanner sc = new Scanner(System.in);

            // Connect to RMI Registry
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            // Get remote service
            GameService service =
                    (GameService) registry.lookup("TreasureHunt");

            // Register explorer
            System.out.print("Enter explorer name: ");

            String name = sc.nextLine();

            String explorerId =
                    service.registerExplorer(name);

            if (explorerId.equals("Maximum explorers reached") ||
                explorerId.equals("Mission has ended") ||
                explorerId.equals("Invalid explorer name")) {

                System.out.println(explorerId);

                return;
            }

            System.out.println(
                    "\nWelcome, " + name
            );

            System.out.println(
                    "Explorer ID: " + explorerId
            );

            // Start heartbeat thread
            heartbeatScheduler.scheduleAtFixedRate(
                () -> {

                    try {

                        service.heartbeat(explorerId);

                    } catch (Exception e) {

                        System.out.println(
                            "Unable to contact server"
                        );
                    }

                },
                0,
                5,
                TimeUnit.SECONDS
            );

            // Game loop
            while (true) {

                String status = service.getStatus();

                if (status.equals("COMPLETED")) {

                    System.out.println(
                        "\nMISSION COMPLETED!"
                    );

                    break;
                }

                if (status.equals("FAILED")) {

                    System.out.println(
                        "\nMISSION FAILED!"
                    );

                    break;
                }

                System.out.println(
                    "\nMission Status: " + status
                );

                // Display map
                System.out.println(service.getGrid());

                // Display explorer information
                System.out.println(
                    service.getExplorerInfo(explorerId)
                );

                // Display remaining treasures
                System.out.println(
                    "\nRemaining Treasures: " +
                    service.getRemainingTreasures()
                );

                // Menu
                System.out.println(
                    "\n1. Move"
                );

                System.out.println(
                    "2. View Shared Discoveries"
                );

                System.out.println(
                    "3. View My Information"
                );

                System.out.println(
                    "4. Reconnect"
                );

                System.out.println(
                    "5. Exit"
                );

                System.out.print("\nEnter choice: ");

                String choice = sc.nextLine();

                switch (choice) {

                    case "1":

                        System.out.println(
                            "\nDirections: UP, DOWN, LEFT, RIGHT"
                        );

                        System.out.print(
                            "Enter direction: "
                        );

                        String direction = sc.nextLine();

                        String result =
                                service.moveExplorer(
                                        explorerId,
                                        direction
                                );

                        System.out.println(
                                "\n" + result
                        );

                        break;

                    case "2":

                        System.out.println(
                                service.getDiscoveries()
                        );

                        break;

                    case "3":

                        System.out.println(
                                service.getExplorerInfo(explorerId)
                        );

                        break;

                    case "4":

                        System.out.println(
                                service.reconnectExplorer(explorerId)
                        );

                        break;

                    case "5":

                        service.disconnectExplorer(explorerId);

                        System.out.println(
                                "Explorer disconnected."
                        );

                        return;

                    default:

                        System.out.println(
                                "Invalid choice"
                        );
                }
            }

        } catch (Exception e) {

            System.out.println(
                    "Client Error: " + e
            );

            e.printStackTrace();

        } finally {

            heartbeatScheduler.shutdownNow();
        }
    }
}
