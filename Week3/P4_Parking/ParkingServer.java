import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class ParkingServer {

    public static void main(String[] args) {
        try {
            Registry registry = LocateRegistry.createRegistry(1099);
            System.out.println("RMI Registry started on port 1099");

            ParkingServiceImpl parkingService = new ParkingServiceImpl();
            registry.rebind("ParkingService", parkingService);

            System.out.println("Distributed Parking Allocation Server is running...");
            System.out.println("Waiting for entry points...");
        } catch (Exception e) {
            System.out.println("Server Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
