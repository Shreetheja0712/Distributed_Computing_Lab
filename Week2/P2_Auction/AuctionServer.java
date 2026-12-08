
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class AuctionServer {

    public static void main(String[] args) {

        try {
            // Start the RMI Registry
            Registry registry = LocateRegistry.createRegistry(1099);

            System.out.println("RMI Registry started on port 1099");

            // Create the auction service
            AuctionServiceImpl auctionService =
                    new AuctionServiceImpl();

            // Register the remote service
            registry.rebind("AuctionService", auctionService);

            System.out.println("Auction Server is running...");
            System.out.println("Starting Price: Rs. 20000");
            System.out.println("Waiting for bidders...");

        } catch (Exception e) {

            System.out.println(
                    "Auction Server Error: " + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}
