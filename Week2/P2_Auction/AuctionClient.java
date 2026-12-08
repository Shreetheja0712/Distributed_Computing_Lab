
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.rmi.RemoteException;
import java.util.Scanner;

public class AuctionClient {

    private static LamportClock clock;

    static class ClientCallback
            extends UnicastRemoteObject
            implements AuctionClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveBidUpdate(Message update)
                throws RemoteException {

            clock.receiveEvent(update.getTimestamp());

            String[] parts = update.getContent().split("\\|", 2);

            if (parts.length == 2) {
                System.out.println(
                        "\n[LIVE UPDATE] New Highest Bid: Rs. "
                        + parts[1] + " by " + parts[0]
                );
            }
        }

        @Override
        public void receiveAuctionResult(Message result)
                throws RemoteException {

            clock.receiveEvent(result.getTimestamp());

            System.out.println(
                    "\n========== AUCTION RESULT =========="
            );

            System.out.println(result.getContent());

            System.out.println(
                    "===================================="
            );
        }
    }

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;

        try {
            System.out.print("Enter Bidder ID: ");
            String bidderId = scanner.nextLine().trim();

            if (bidderId.isEmpty()) {
                System.out.println("Bidder ID cannot be empty.");
                return;
            }

            // Initialize independent Lamport clock
            clock = new LamportClock(bidderId);

            clock.tick();

            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            AuctionService auctionService =
                    (AuctionService) registry.lookup("AuctionService");

            System.out.println("\nConnected to Auction Server!");

            callback = new ClientCallback();

            // Register bidder
            int joinTimestamp = clock.sendEvent();

            auctionService.joinAuction(
                    bidderId,
                    callback,
                    joinTimestamp
            );

            System.out.println("Successfully joined the auction.");

            // Request current auction status
            int statusTimestamp = clock.sendEvent();

            Message status = auctionService.getAuctionStatus(
                    statusTimestamp
            );

            clock.receiveEvent(status.getTimestamp());

            String[] statusParts =
                    status.getContent().split("\\|", 2);

            System.out.println("\nCurrent Highest Bid: Rs. "
                    + statusParts[1]);

            // Bidder interaction
            while (true) {

                System.out.println("\n========== AUCTION MENU ==========");
                System.out.println("1. Place Bid");
                System.out.println("2. Check Auction Status");
                System.out.println("3. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {

                    System.out.print("Enter your bid amount: Rs. ");

                    String amount = scanner.nextLine().trim();

                    try {
                        double bidAmount = Double.parseDouble(amount);

                        if (!Double.isFinite(bidAmount)
                                || bidAmount <= 0) {
                            System.out.println("Enter a valid positive amount.");
                            continue;
                        }

                    } catch (NumberFormatException e) {
                        System.out.println("Invalid bid amount.");
                        continue;
                    }

                    int bidTimestamp = clock.sendEvent();

                    Message bid = new Message(
                            bidderId,
                            amount,
                            bidTimestamp
                    );

                    Message response =
                            auctionService.placeBid(bid);

                    clock.receiveEvent(response.getTimestamp());

                    System.out.println(
                            "\nServer Response: " + response.getContent()
                    );

                } else if (choice.equals("2")) {

                    int timestamp = clock.sendEvent();

                    Message currentStatus =
                            auctionService.getAuctionStatus(timestamp);

                    clock.receiveEvent(currentStatus.getTimestamp());

                    String[] parts =
                            currentStatus.getContent().split("\\|", 2);

                    System.out.println(
                            "\nHighest Bidder: " + parts[0]
                    );

                    System.out.println(
                            "Highest Bid: Rs. " + parts[1]
                    );

                } else if (choice.equals("3")) {

                    System.out.println("Leaving the auction client...");
                    break;

                } else {

                    System.out.println("Invalid choice. Try again.");
                }
            }

        } catch (Exception e) {

            System.out.println(
                    "Auction Client Error: " + e.getMessage()
            );

            e.printStackTrace();

        } finally {

            if (callback != null) {
                try {
                    UnicastRemoteObject.unexportObject(callback, true);
                } catch (Exception e) {
                    System.out.println("Callback cleanup failed.");
                }
            }

            scanner.close();
        }
    }
}
