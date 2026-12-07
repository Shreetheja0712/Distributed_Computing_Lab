import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;


public class GameClient {

    static void drawBoard(char[][] board) {
        System.out.println("\nCurrent Board:");
        for (int i = 0; i < 3; i++) {
            System.out.println(
                " " + board[i][0] + " | " +
                board[i][1] + " | " +
                board[i][2]
            );
            if (i < 2) {
                System.out.println("---+---+---");
            }
        }
    }

    public static void main(String[] args) {
        try {
            System.out.println("Connecting to Tic Tac Toe Game Server...");
            Registry registry = LocateRegistry.getRegistry("localhost", 1099);

            GameService service = (GameService) registry.lookup("GameService");

            Scanner sc = new Scanner(System.in);

            System.out.print("Enter your name: ");
            String name = sc.nextLine();

            String playerId = service.registerPlayer(name);

            if (playerId == null) {
                System.out.println("Failed to register player.");
                return;
            }

            String playerInfo = service.getPlayerName(playerId);

            char symbol = service.getPlayerSymbol(playerId);

            System.out.println("Welcome " + playerInfo + "! You have joined the game.");
            System.out.println("You are Player " + symbol);


            while (true) {

                String status = service.getStatus();

                if (status.equals("WAITING")) {
                    System.out.println("Waiting for another player...");
                    Thread.sleep(2000);
                    continue;
                }


                char[][] board = service.getBoard();

                
                
                if (status.equals("X_WON") ||
                status.equals("O_WON") ||
                status.equals("DRAW")) {
                    
                    System.out.println("\nGame Over: " + status);
                    drawBoard(board);
                    break;
                }

                // Check whose turn it is
                char currentPlayer = service.getcurrentPlayer();

                if (currentPlayer == symbol) {

                    drawBoard(board);

                    System.out.println("\nYour turn (" + symbol + ")");

                    System.out.print("Enter row (0-2): ");
                    int row = sc.nextInt();

                    System.out.print("Enter column (0-2): ");
                    int col = sc.nextInt();

                    String result = service.makeMove(playerId, row, col);

                    System.out.println(result);

                } else {

                    System.out.println("\nOpponent's turn. Waiting...");
                    Thread.sleep(2000);
                }
            }

        } catch (Exception e) {

            System.out.println("Client Error: " + e);
            e.printStackTrace();
        }
        finally {
            System.out.println("Exiting the game.");
            
        }
    }
}