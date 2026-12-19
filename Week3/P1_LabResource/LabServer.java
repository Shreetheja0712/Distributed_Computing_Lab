import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class LabServer {

    public static void main(String[] args) {
        try {
            Registry registry = LocateRegistry.createRegistry(1099);
            System.out.println("RMI Registry started on port 1099");

            LabServiceImpl labService = new LabServiceImpl();
            registry.rebind("LabService", labService);

            System.out.println("Lab Resource Allocation Server is running...");
            System.out.println("Waiting for students...");
        } catch (Exception e) {
            System.out.println("Server Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
