import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class PrinterClient {

    private static LamportClock clock;
    private static final List<Event> eventLog = new ArrayList<>();

    private static synchronized void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        eventLog.add(event);
        System.out.println(event);
    }

    static class ClientCallback extends UnicastRemoteObject implements PrinterClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveJobUpdate(Message update) throws RemoteException {
            clock.receiveEvent(update.getTimestamp());
            logEvent("Job Update Received: " + update.getContent());
            System.out.println("\n[PRINTER BROADCAST] " + update.getContent());
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;

        try {
            System.out.print("Enter Client ID: ");
            String clientId = scanner.nextLine().trim();

            if (clientId.isEmpty()) {
                System.out.println("Client ID cannot be empty.");
                return;
            }

            clock = new LamportClock(clientId);
            clock.tick();
            logEvent("Print Client Initialized");

            Registry registry = LocateRegistry.getRegistry("localhost", 1099);
            PrinterService service = (PrinterService) registry.lookup("PrinterService");
            System.out.println("Connected to Printer Server!");

            callback = new ClientCallback();
            int joinTs = clock.sendEvent();
            service.registerClient(clientId, callback, joinTs);
            logEvent("Client Registration Sent");

            while (true) {
                System.out.println("\n===== PRINTER SCHEDULING MENU =====");
                System.out.println("1. View Printers & Queue");
                System.out.println("2. Submit Print Job");
                System.out.println("3. Complete Print Job");
                System.out.println("4. Cancel Print Job");
                System.out.println("5. Toggle Printer Availability");
                System.out.println("6. View Print Job Logs");
                System.out.println("7. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    int ts = clock.sendEvent();
                    Message res = service.getQueueAndPrinters(ts);
                    clock.receiveEvent(res.getTimestamp());
                    logEvent("Queue Status Received");
                    System.out.println("\n" + res.getContent());

                } else if (choice.equals("2")) {
                    System.out.print("Enter Document Name: ");
                    String doc = scanner.nextLine().trim();
                    System.out.print("Enter Page Count: ");
                    String pages = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    Message req = new Message(clientId, doc + "|" + pages, ts);
                    logEvent("Print Job Submitted: " + doc + " (" + pages + "p)");
                    Message resp = service.submitPrintJob(req);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Job Submission Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("3")) {
                    System.out.print("Enter Job ID (e.g., JOB-1): ");
                    String jobId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Complete Job Requested: " + jobId);
                    Message resp = service.completeJob(clientId, jobId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Complete Job Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("4")) {
                    System.out.print("Enter Job ID to cancel: ");
                    String jobId = scanner.nextLine().trim();

                    int ts = clock.sendEvent();
                    logEvent("Cancel Job Requested: " + jobId);
                    Message resp = service.cancelJob(clientId, jobId, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Cancel Job Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("5")) {
                    System.out.print("Enter Printer ID (PRINTER-1 or PRINTER-2): ");
                    String pId = scanner.nextLine().trim();
                    System.out.print("Set Available? (true/false): ");
                    boolean avail = Boolean.parseBoolean(scanner.nextLine().trim());

                    int ts = clock.sendEvent();
                    logEvent("Printer Availability Toggle: " + pId + "=" + avail);
                    Message resp = service.setPrinterAvailability(clientId, pId, avail, ts);
                    clock.receiveEvent(resp.getTimestamp());
                    logEvent("Printer Toggle Response: " + resp.getContent());
                    System.out.println("\nServer Response: " + resp.getContent());

                } else if (choice.equals("6")) {
                    System.out.println("\n===== CLIENT EVENT LOG =====");
                    for (Event e : eventLog) {
                        System.out.println(e);
                    }
                    List<Event> serverLog = service.getPrintJobLog();
                    System.out.println("\n===== SERVER PRINT JOB LOG (ORDERED) =====");
                    for (Event e : serverLog) {
                        System.out.println(e);
                    }

                } else if (choice.equals("7")) {
                    int ts = clock.sendEvent();
                    logEvent("Disconnect Requested");
                    service.disconnectClient(clientId, ts);
                    System.out.println("Disconnected from Printer Server.");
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
