import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;

public class NimClient {

    public static void main(String[] args) {

        try {

            Scanner sc = new Scanner(System.in);

            // Connect to RMI Registry
            Registry registry =
                LocateRegistry.getRegistry("localhost", 1099);

            // Get remote service
            NimService service =
                (NimService) registry.lookup("NimService");

            // Register player
            System.out.print("Enter your name: ");

            String name = sc.nextLine();

            String playerId =
                service.registerPlayer(name);

            if (playerId.startsWith("ERROR:")) {

                System.out.println(playerId);

                return;
            }

            System.out.println("\nWelcome " + name);

            System.out.println(
                "Registered Players: " +
                service.getPlayerCount()
            );

            // Wait for game to start
            while (service.getStatus().equals("WAITING")) {

                System.out.println(
                    "\nWaiting for other players..."
                );

                System.out.println(
                    "Enter 'start' when at least two players have joined."
                );

                String input = sc.nextLine();

                if (input.equalsIgnoreCase("start")) {

                    String result =
                        service.startGame(playerId);

                    System.out.println(result);

                    if (service.getStatus().equals("IN_PROGRESS")) {
                        break;
                    }
                }
            }

            // Game loop
            while (true) {

                String status = service.getStatus();

                // Check game termination
                if (status.equals("FINISHED")) {

                    System.out.println("\nGAME OVER!");

                    System.out.println(
                        "Winner: " + service.getWinner()
                    );

                    break;
                }

                // Display piles
                int[] piles = service.getPiles();

                System.out.println("\n--------------------");

                System.out.println("Current Piles:");

                for (int i = 0; i < piles.length; i++) {

                    System.out.println(
                        "Pile " + (i + 1) +
                        ": " + piles[i] + " objects"
                    );
                }

                // Current player
                String currentPlayer =
                    service.getCurrentPlayer();

                int remainingTime =
                    service.getTimeRemaining();

                System.out.println(
                    "\nCurrent Turn: " + currentPlayer
                );

                System.out.println(
                    "Time Remaining: " +
                    remainingTime + " seconds"
                );

                // Check whether it is our turn
                if (currentPlayer.equals(name)) {

                    System.out.println("\nYour turn!");

                    System.out.print(
                        "Enter pile number (1-3): "
                    );

                    int pile = Integer.parseInt(sc.nextLine());

                    System.out.print(
                        "Enter number of objects to remove: "
                    );

                    int count = Integer.parseInt(sc.nextLine());

                    // Convert pile number to zero-based index
                    String result = service.makeMove(
                        playerId,
                        pile - 1,
                        count
                    );

                    System.out.println("\n" + result);

                } else {

                    System.out.println(
                        "\nWaiting for " + currentPlayer + "..."
                    );

                    Thread.sleep(2000);
                }
            }

        } catch (Exception e) {

            System.out.println("Client Error: " + e);

            e.printStackTrace();
        }
    }
}