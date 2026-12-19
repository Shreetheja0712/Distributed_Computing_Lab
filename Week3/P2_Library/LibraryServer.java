import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class LibraryServer {

    public static void main(String[] args) {
        try {
            Registry registry = LocateRegistry.createRegistry(1099);
            System.out.println("RMI Registry started on port 1099");

            LibraryServiceImpl libraryService = new LibraryServiceImpl();
            registry.rebind("LibraryService", libraryService);

            System.out.println("Distributed Library Server is running...");
            System.out.println("Waiting for library branches...");
        } catch (Exception e) {
            System.out.println("Server Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
