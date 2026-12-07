package Week1.Mastermind.src;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;

public class GameClient {

    public static void main(String[] args) {

        try {

            Scanner sc = new Scanner(System.in);

            // Connect to RMI Registry
            Registry registry =
                    LocateRegistry.getRegistry(
                            "localhost", 1099
                    );

            // Get Game Service
            GameService service =
                    (GameService) registry.lookup(
                            "GameService"
                    );

            // Register player
            System.out.print("Enter your name: ");

            String name = sc.nextLine();

            String playerId =
                    service.registerPlayer(name);

            if (playerId.startsWith("ERROR:")) {

                System.out.println(playerId);

                return;
            }

            System.out.println(
                    "\nWelcome " + name
            );

            System.out.println(
                    "You have joined the Mastermind game!"
            );

            // Game loop
            while (true) {

                String status = service.getStatus();

                // Check winner
                if (status.equals("WON")) {

                    System.out.println(
                            "\nGAME OVER!"
                    );

                    System.out.println(
                            "Winner: " + service.getWinner()
                    );

                    break;
                }

                // Display status
                System.out.println(
                        "\nGame Status: " + status
                );

                System.out.println(
                        "Total Guesses: "
                                + service.getGuessCount()
                );

                if (status.equals("EVALUATING")) {

                    System.out.println(
                            "Evaluating your guess..."
                    );

                    Thread.sleep(1000);

                    continue;
                }

                // Get guess
                System.out.print(
                        "\nEnter your four-digit guess: "
                );

                String guess = sc.nextLine();

                // Submit guess
                String result =
                        service.submitGuess(
                                playerId,
                                guess
                        );

                System.out.println(
                        "\nFeedback:\n" + result
                );
            }

        } catch (Exception e) {

            System.out.println(
                    "Client Error: " + e
            );

            e.printStackTrace();
        }
    }
}
