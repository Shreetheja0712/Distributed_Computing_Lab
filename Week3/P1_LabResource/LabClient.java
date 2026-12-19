import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class LabClient {

    private static LamportClock clock;
    private static final List<Event> eventLog = new ArrayList<>();

    private static synchronized void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        eventLog.add(event);
        System.out.println(event);
    }

    static class ClientCallback extends UnicastRemoteObject implements LabClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveResourceUpdate(Message update) throws RemoteException {
            clock.receiveEvent(update.getTimestamp());
            logEvent("Resource Update Received: " + update.getContent());
            System.out.println("\n[BROADCAST] " + update.getContent());
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;
        LabService labService = null;
        String studentId = null;

        try {
            System.out.print("Enter Student ID: ");
            studentId = scanner.nextLine().trim();

            if (studentId.isEmpty()) {
                System.out.println("Student ID cannot be empty.");
                return;
            }

            clock = new LamportClock(studentId);
            clock.tick();
            logEvent("Client Initialized");

            Registry registry = LocateRegistry.getRegistry("localhost", 1099);
            labService = (LabService) registry.lookup("LabService");
            System.out.println("Connected to Lab Resource Server!");

            callback = new ClientCallback();
            int joinTs = clock.sendEvent();
            labService.registerStudent(studentId, callback, joinTs);
            logEvent("Registration Request Sent");

            while (true) {
                System.out.println("\n===== LAB RESOURCE MENU =====");
                System.out.println("1. View Resources");
                System.out.println("2. Request Resource");
                System.out.println("3. Release Resource");
                System.out.println("4. View Event Logs");
                System.out.println("5. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    int ts = clock.sendEvent();
                    Message res = labService.getResources(ts);
                    clock.receiveEvent(res.getTimestamp());
                    logEvent("Resource Status Received");
                    System.out.println("\nResources: " + res.getContent());

                } else if (choice.equals("2")) {
                    System.out.print("Enter Resource ID (PC-1, PC-2, PRINTER-1, SCANNER-1): ");
                    String resId = scanner.nextLine().trim();
                    System.out.print("Enter Priority (1=HIGH, 2=NORMAL, 3=LOW): ");
                    String prio = scanner.nextLine().trim();

                    int reqTs = clock.sendEvent();
                    Message req = new Message(studentId, resId + "|" + prio, reqTs);
                    logEvent("Resource Request Sent: " + resId + " (prio=" + prio + ")");

                    Message resp = labService.requestResource(req);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Request Response Received: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("3")) {
                    System.out.print("Enter Resource ID to release: ");
                    String resId = scanner.nextLine().trim();

                    int relTs = clock.sendEvent();
                    logEvent("Release Request Sent: " + resId);
                    Message resp = labService.releaseResource(studentId, resId, relTs);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Release Response Received: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("4")) {
                    System.out.println("\n===== CLIENT EVENT LOG =====");
                    for (Event e : eventLog) {
                        System.out.println(e);
                    }
                    List<Event> serverLog = labService.getAllocationLog();
                    System.out.println("\n===== SERVER ALLOCATION LOG (ORDERED) =====");
                    for (Event e : serverLog) {
                        System.out.println(e);
                    }

                } else if (choice.equals("5")) {
                    int discTs = clock.sendEvent();
                    logEvent("Disconnect Requested");
                    labService.disconnectStudent(studentId, discTs);
                    System.out.println("Disconnected from Lab Server.");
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
