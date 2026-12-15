
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class AuctionClient {

    private static LamportClock clock;
    private static final List<Event> eventLog =
            new ArrayList<>();

    private static synchronized void logEvent(String description) {
        Event event = new Event(
                clock.getProcessId(),
                description,
                clock.getClock()
        );
        eventLog.add(event);
        System.out.println(event);
    }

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
            logEvent("Bid Update Received");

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
            logEvent("Auction Result Received");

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
            logEvent("Client Initialized");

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
            logEvent("Join Request Sent");

            System.out.println("Successfully joined the auction.");

            // Request current auction status
            int statusTimestamp = clock.sendEvent();

            Message status = auctionService.getAuctionStatus(
                    statusTimestamp
            );

            clock.receiveEvent(status.getTimestamp());
            logEvent("Initial Status Received");

            String[] statusParts =
                    status.getContent().split("\\|");

            System.out.println("\nItem: " + statusParts[0]
                    + " | Current Highest Bid: Rs. " + statusParts[1]
                    + " | Highest Bidder: " + statusParts[2]
                    + " | Active: " + statusParts[3]);

            // Bidder interaction
            while (true) {

                System.out.println("\n========== AUCTION MENU ==========");
                System.out.println("1. Place Bid");
                System.out.println("2. Check Auction Status");
                System.out.println("3. End Auction");
                System.out.println("4. View Event Logs");
                System.out.println("5. Exit");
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

                    logEvent("Bid Submitted: Rs. " + amount);
                    Message response =
                            auctionService.placeBid(bid);

                    clock.receiveEvent(response.getTimestamp());
                    logEvent("Bid Response Received");

                    System.out.println(
                            "\nServer Response: " + response.getContent()
                    );

                } else if (choice.equals("2")) {

                    int timestamp = clock.sendEvent();

                    Message currentStatus =
                            auctionService.getAuctionStatus(timestamp);

                    clock.receiveEvent(currentStatus.getTimestamp());
                    logEvent("Auction Status Received");

                    String[] parts =
                            currentStatus.getContent().split("\\|");

                    System.out.println("\nItem: " + parts[0]);
                    System.out.println("Highest Bid: Rs. " + parts[1]);
                    System.out.println("Highest Bidder: " + parts[2]);
                    System.out.println("Auction Active: " + parts[3]);

                } else if (choice.equals("3")) {

                    int timestamp = clock.sendEvent();
                    logEvent("End Auction Requested");

                    Message endResult =
                            auctionService.endAuction(timestamp);

                    clock.receiveEvent(endResult.getTimestamp());
                    logEvent("Auction End Confirmed");

                    System.out.println(
                            "\nAuction Ended: " + endResult.getContent()
                    );

                } else if (choice.equals("4")) {

                    System.out.println("\n===== CLIENT EVENT LOG =====");
                    for (Event event : eventLog) {
                        System.out.println(event);
                    }

                    List<Event> serverLog =
                            auctionService.getServerEventLog();
                    System.out.println("\n===== SERVER EVENT LOG (ORDERED) =====");
                    for (Event event : serverLog) {
                        System.out.println(event);
                    }

                } else if (choice.equals("5")) {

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
