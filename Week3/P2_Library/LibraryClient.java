import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class LibraryClient {

    private static LamportClock clock;
    private static final List<Event> eventLog = new ArrayList<>();

    private static synchronized void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        eventLog.add(event);
        System.out.println(event);
    }

    static class ClientCallback extends UnicastRemoteObject implements LibraryClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveAvailabilityUpdate(Message update) throws RemoteException {
            clock.receiveEvent(update.getTimestamp());
            logEvent("Availability Update Received: " + update.getContent());
            System.out.println("\n[BRANCH BROADCAST] " + update.getContent());
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;

        try {
            System.out.print("Enter Branch ID: ");
            String branchId = scanner.nextLine().trim();

            if (branchId.isEmpty()) {
                System.out.println("Branch ID cannot be empty.");
                return;
            }

            clock = new LamportClock(branchId);
            clock.tick();
            logEvent("Branch Client Initialized");

            Registry registry = LocateRegistry.getRegistry("localhost", 1099);
            LibraryService service = (LibraryService) registry.lookup("LibraryService");
            System.out.println("Connected to Library Server!");

            callback = new ClientCallback();
            int joinTs = clock.sendEvent();
            service.registerBranch(branchId, callback, joinTs);
            logEvent("Branch Registration Sent");

            while (true) {
                System.out.println("\n===== LIBRARY BRANCH MENU =====");
                System.out.println("1. Search Books");
                System.out.println("2. Reserve Book");
                System.out.println("3. Issue Reserved Book");
                System.out.println("4. Return Issued Book");
                System.out.println("5. Cancel Reservation");
                System.out.println("6. View Event History");
                System.out.println("7. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    System.out.print("Enter search keyword (blank for all): ");
                    String query = scanner.nextLine();
                    int ts = clock.sendEvent();
                    Message res = service.searchBooks(query, ts);
                    clock.receiveEvent(res.getTimestamp());
                    logEvent("Book Search Results Received");
                    System.out.println("\nCatalog: " + res.getContent());

                } else if (choice.equals("2")) {
                    System.out.print("Enter Book ID (e.g., B001): ");
                    String bookId = scanner.nextLine().trim();
                    System.out.print("Enter User ID: ");
                    String userId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    Message req = new Message(branchId, bookId + "|" + userId, ts);
                    logEvent("Reservation Request Sent: " + bookId + " for " + userId);
                    Message resp = service.reserveBook(req);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Reservation Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("3")) {
                    System.out.print("Enter Book ID: ");
                    String bookId = scanner.nextLine().trim();
                    System.out.print("Enter User ID: ");
                    String userId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Issue Request Sent: " + bookId + " for " + userId);
                    Message resp = service.issueBook(branchId, bookId, userId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Issue Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("4")) {
                    System.out.print("Enter Book ID: ");
                    String bookId = scanner.nextLine().trim();
                    System.out.print("Enter User ID: ");
                    String userId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Return Request Sent: " + bookId + " for " + userId);
                    Message resp = service.returnBook(branchId, bookId, userId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Return Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("5")) {
                    System.out.print("Enter Book ID: ");
                    String bookId = scanner.nextLine().trim();
                    System.out.print("Enter User ID: ");
                    String userId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Cancel Request Sent: " + bookId + " for " + userId);
                    Message resp = service.cancelReservation(branchId, bookId, userId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Cancel Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("6")) {
                    System.out.println("\n===== BRANCH EVENT LOG =====");
                    for (Event e : eventLog) {
                        System.out.println(e);
                    }
                    List<Event> history = service.getReservationHistory();
                    System.out.println("\n===== SERVER RESERVATION HISTORY (ORDERED) =====");
                    for (Event e : history) {
                        System.out.println(e);
                    }

                } else if (choice.equals("7")) {
                    System.out.println("Exiting library branch client...");
                    break;

                } else {
                    System.out.println("Invalid choice. Try again.");
                }
            }
        } catch (Exception e) {
            System.out.println("Client Error: " + e.getMessage());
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
