import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class ParkingClient {

    private static LamportClock clock;
    private static final List<Event> eventLog = new ArrayList<>();

    private static synchronized void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        eventLog.add(event);
        System.out.println(event);
    }

    static class ClientCallback extends UnicastRemoteObject implements ParkingClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveAvailabilityUpdate(Message update) throws RemoteException {
            clock.receiveEvent(update.getTimestamp());
            logEvent("Parking Update Received: " + update.getContent());
            System.out.println("\n[GATE BROADCAST] " + update.getContent());
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;

        try {
            System.out.print("Enter Entry Point ID (e.g., Gate-1): ");
            String gateId = scanner.nextLine().trim();

            if (gateId.isEmpty()) {
                System.out.println("Entry Point ID cannot be empty.");
                return;
            }

            clock = new LamportClock(gateId);
            clock.tick();
            logEvent("Entry Point Client Initialized");

            Registry registry = LocateRegistry.getRegistry("localhost", 1099);
            ParkingService service = (ParkingService) registry.lookup("ParkingService");
            System.out.println("Connected to Parking Server!");

            callback = new ClientCallback();
            int joinTs = clock.sendEvent();
            service.registerEntryPoint(gateId, callback, joinTs);
            logEvent("Entry Point Registration Sent");

            while (true) {
                System.out.println("\n===== PARKING ENTRY MENU =====");
                System.out.println("1. View Parking Spaces");
                System.out.println("2. Request Parking (Vehicle Entry)");
                System.out.println("3. Vehicle Exit");
                System.out.println("4. View Event Logs");
                System.out.println("5. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    int ts = clock.sendEvent();
                    Message res = service.getParkingStatus(ts);
                    clock.receiveEvent(res.getTimestamp());
                    logEvent("Parking Status Received");
                    System.out.println("\n" + res.getContent());

                } else if (choice.equals("2")) {
                    System.out.print("Enter Vehicle ID (e.g., KA01AB1234): ");
                    String vehicleId = scanner.nextLine().trim();
                    System.out.print("Enter Space ID (S1, S2, S3 or AUTO): ");
                    String spaceId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    Message req = new Message(gateId, vehicleId + "|" + spaceId, ts);
                    logEvent("Parking Request Sent: " + vehicleId + " -> " + spaceId);
                    Message resp = service.requestParking(req);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Parking Response Received: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("3")) {
                    System.out.print("Enter Exiting Vehicle ID: ");
                    String vehicleId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Vehicle Exit Sent: " + vehicleId);
                    Message resp = service.exitParking(gateId, vehicleId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Vehicle Exit Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("4")) {
                    System.out.println("\n===== ENTRY POINT EVENT LOG =====");
                    for (Event e : eventLog) {
                        System.out.println(e);
                    }
                    List<Event> serverLog = service.getEventLog();
                    System.out.println("\n===== SERVER PARKING EVENT LOG (ORDERED) =====");
                    for (Event e : serverLog) {
                        System.out.println(e);
                    }

                } else if (choice.equals("5")) {
                    int ts = clock.sendEvent();
                    logEvent("Disconnect Requested");
                    service.disconnectEntryPoint(gateId, ts);
                    System.out.println("Entry point disconnected.");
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
