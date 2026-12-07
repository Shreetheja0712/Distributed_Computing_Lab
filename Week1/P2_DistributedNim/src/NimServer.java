import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class NimServer {

    public static void main(String[] args) {

        try {

            // Start RMI Registry
            Registry registry =
                LocateRegistry.createRegistry(1099);

            // Create game service
            NimService service =
                new NimServiceImpl();

            // Register remote object
            registry.rebind("NimService", service);

            System.out.println("Nim Game Server Started!");

            System.out.println("Waiting for players...");

        } catch (Exception e) {

            System.out.println("Server Error: " + e);

            e.printStackTrace();
        }
    }
}