import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class PrinterServer {

    public static void main(String[] args) {
        try {
            Registry registry = LocateRegistry.createRegistry(1099);
            System.out.println("RMI Registry started on port 1099");

            PrinterServiceImpl printerService = new PrinterServiceImpl();
            registry.rebind("PrinterService", printerService);

            System.out.println("Distributed Printer Scheduling Server is running...");
            System.out.println("Waiting for print clients...");
        } catch (Exception e) {
            System.out.println("Server Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
