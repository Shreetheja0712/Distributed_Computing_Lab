import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class PrinterServiceImpl extends UnicastRemoteObject
        implements PrinterService {

    private final LamportClock clock = new LamportClock("PRINT_SERVER");
    private final Map<String, PrinterClientCallback> clients = new LinkedHashMap<>();
    private final Map<String, PrinterState> printers = new LinkedHashMap<>();
    private final Map<String, PrintJob> jobsById = new LinkedHashMap<>();
    private final PriorityQueue<PrintJob> jobQueue;
    private final List<Event> jobLog = new ArrayList<>();
    private int nextJobSeq = 1;

    private static class PrinterState {
        final String id;
        String status; // AVAILABLE, PRINTING, OFFLINE
        String activeJobId;

        PrinterState(String id) {
            this.id = id;
            this.status = "AVAILABLE";
            this.activeJobId = null;
        }
    }

    private static class PrintJob {
        final String jobId;
        final String clientId;
        final String docName;
        final int pages;
        final int timestamp;
        String status; // QUEUED, PRINTING, COMPLETED, CANCELLED
        String assignedPrinter;

        PrintJob(String jobId, String clientId, String docName, int pages, int timestamp) {
            this.jobId = jobId;
            this.clientId = clientId;
            this.docName = docName;
            this.pages = pages;
            this.timestamp = timestamp;
            this.status = "QUEUED";
        }
    }

    private static final Comparator<PrintJob> JOB_ORDER =
            Comparator.comparingInt((PrintJob j) -> j.timestamp)
                      .thenComparing(j -> j.clientId)
                      .thenComparing(j -> j.jobId);

    public PrinterServiceImpl() throws RemoteException {
        super();
        this.jobQueue = new PriorityQueue<>(JOB_ORDER);

        printers.put("PRINTER-1", new PrinterState("PRINTER-1"));
        printers.put("PRINTER-2", new PrinterState("PRINTER-2"));

        clock.tick();
        logEvent("Print Scheduler Initialized (PRINTER-1, PRINTER-2)");
    }

    private void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        jobLog.add(event);
        System.out.println(event);
    }

    @Override
    public synchronized void registerClient(
            String clientId,
            PrinterClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new RemoteException("Invalid client ID.");
        }
        if (clients.containsKey(clientId)) {
            throw new RemoteException("Client already registered: " + clientId);
        }

        clients.put(clientId, callback);
        clock.tick();
        logEvent("Print Client Registered: " + clientId);
    }

    @Override
    public Message submitPrintJob(Message request) throws RemoteException {
        String clientId = request.getSenderId();
        int reqTs = request.getTimestamp();
        List<Map.Entry<String, PrinterClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(reqTs);

            if (!clients.containsKey(clientId)) {
                clock.tick();
                logEvent("Invalid Print Job (Unregistered Client): " + clientId);
                return new Message("PRINT_SERVER", "REJECTED|Client not registered", clock.sendEvent());
            }

            String[] parts = request.getContent().split("\\|", 2);
            if (parts.length != 2 || parts[0].trim().isEmpty()) {
                clock.tick();
                logEvent("Invalid Job Format from " + clientId);
                return new Message("PRINT_SERVER", "REJECTED|Use format docName|pages", clock.sendEvent());
            }

            String docName = parts[0].trim();
            int pages;
            try {
                pages = Integer.parseInt(parts[1].trim());
                if (pages <= 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                clock.tick();
                logEvent("Invalid Page Count from " + clientId + ": " + parts[1]);
                return new Message("PRINT_SERVER", "REJECTED|Pages must be a positive integer", clock.sendEvent());
            }

            String jobId = "JOB-" + (nextJobSeq++);
            PrintJob job = new PrintJob(jobId, clientId, docName, pages, reqTs);
            jobsById.put(jobId, job);
            jobQueue.add(job);

            clock.tick();
            logEvent("Print Job Queued: " + jobId + " (" + docName + ", " + pages + "p) by "
                    + clientId + " (reqTs=" + reqTs + ")");

            schedulePendingJobs(broadcasts);
            targets.addAll(clients.entrySet());

            String statusNote = job.status.equals("PRINTING")
                    ? "PRINTING|" + jobId + " assigned to " + job.assignedPrinter + " (reqTs=" + reqTs + ")"
                    : "QUEUED|" + jobId + " waiting in Lamport queue (reqTs=" + reqTs + ")";
            reply = new Message("PRINT_SERVER", statusNote, clock.sendEvent());
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
        return reply;
    }

    private void schedulePendingJobs(List<Message> broadcasts) {
        while (!jobQueue.isEmpty()) {
            PrinterState freePrinter = findAvailablePrinter();
            if (freePrinter == null) {
                break;
            }
            PrintJob next = jobQueue.poll();
            if (!"QUEUED".equals(next.status) || !clients.containsKey(next.clientId)) {
                continue;
            }
            freePrinter.status = "PRINTING";
            freePrinter.activeJobId = next.jobId;
            next.status = "PRINTING";
            next.assignedPrinter = freePrinter.id;

            clock.tick();
            logEvent("Printer Allocated: " + freePrinter.id + " -> " + next.jobId
                    + " (" + next.clientId + ", reqTs=" + next.timestamp + ")");
            broadcasts.add(new Message(
                    "PRINT_SERVER",
                    next.jobId + "|PRINTING|" + freePrinter.id + "|" + next.clientId,
                    clock.sendEvent()
            ));
        }
    }

    private PrinterState findAvailablePrinter() {
        for (PrinterState p : printers.values()) {
            if ("AVAILABLE".equals(p.status)) {
                return p;
            }
        }
        return null;
    }

    @Override
    public Message completeJob(String clientId, String jobId, int timestamp) throws RemoteException {
        List<Map.Entry<String, PrinterClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            if (!clients.containsKey(clientId)) {
                return new Message("PRINT_SERVER", "REJECTED|Client not registered", clock.sendEvent());
            }

            String id = jobId == null ? "" : jobId.trim().toUpperCase();
            PrintJob job = jobsById.get(id);
            if (job == null || !job.clientId.equals(clientId)) {
                clock.tick();
                logEvent("Invalid Complete Request: " + id + " by " + clientId);
                return new Message("PRINT_SERVER", "REJECTED|Job not found for client", clock.sendEvent());
            }

            if (!"PRINTING".equals(job.status)) {
                clock.tick();
                logEvent("Invalid Complete State: " + id + " is " + job.status);
                return new Message("PRINT_SERVER", "REJECTED|Job is not currently printing (" + job.status + ")", clock.sendEvent());
            }

            PrinterState printer = printers.get(job.assignedPrinter);
            if (printer != null && !"OFFLINE".equals(printer.status)) {
                printer.status = "AVAILABLE";
                printer.activeJobId = null;
            }
            job.status = "COMPLETED";

            clock.tick();
            logEvent("Print Job Completed: " + job.jobId + " on " + job.assignedPrinter + " by " + clientId);
            targets.addAll(clients.entrySet());
            broadcasts.add(new Message(
                    "PRINT_SERVER",
                    job.jobId + "|COMPLETED|" + job.assignedPrinter + "|" + clientId,
                    clock.sendEvent()
            ));

            schedulePendingJobs(broadcasts);
            reply = new Message("PRINT_SERVER", "COMPLETED|" + job.jobId + " finished", clock.sendEvent());
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
        return reply;
    }

    @Override
    public Message cancelJob(String clientId, String jobId, int timestamp) throws RemoteException {
        List<Map.Entry<String, PrinterClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            if (!clients.containsKey(clientId)) {
                return new Message("PRINT_SERVER", "REJECTED|Client not registered", clock.sendEvent());
            }

            String id = jobId == null ? "" : jobId.trim().toUpperCase();
            PrintJob job = jobsById.get(id);
            if (job == null || !job.clientId.equals(clientId)) {
                clock.tick();
                logEvent("Invalid Cancel Request: " + id + " by " + clientId);
                return new Message("PRINT_SERVER", "REJECTED|Job not found for client", clock.sendEvent());
            }

            if ("COMPLETED".equals(job.status) || "CANCELLED".equals(job.status)) {
                clock.tick();
                logEvent("Invalid Cancel State: " + id + " already " + job.status);
                return new Message("PRINT_SERVER", "REJECTED|Job already " + job.status, clock.sendEvent());
            }

            if ("QUEUED".equals(job.status)) {
                jobQueue.remove(job);
            } else if ("PRINTING".equals(job.status)) {
                PrinterState printer = printers.get(job.assignedPrinter);
                if (printer != null && !"OFFLINE".equals(printer.status)) {
                    printer.status = "AVAILABLE";
                    printer.activeJobId = null;
                }
            }

            job.status = "CANCELLED";
            clock.tick();
            logEvent("Print Job Cancelled: " + job.jobId + " by " + clientId);

            targets.addAll(clients.entrySet());
            broadcasts.add(new Message("PRINT_SERVER", job.jobId + "|CANCELLED|" + clientId, clock.sendEvent()));

            schedulePendingJobs(broadcasts);
            reply = new Message("PRINT_SERVER", "CANCELLED|" + job.jobId + " cancelled", clock.sendEvent());
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
        return reply;
    }

    @Override
    public Message setPrinterAvailability(
            String clientId,
            String printerId,
            boolean available,
            int timestamp) throws RemoteException {

        List<Map.Entry<String, PrinterClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            String pId = printerId == null ? "" : printerId.trim().toUpperCase();
            PrinterState printer = printers.get(pId);
            if (printer == null) {
                clock.tick();
                logEvent("Invalid Printer ID: " + pId);
                return new Message("PRINT_SERVER", "REJECTED|Unknown printer: " + pId, clock.sendEvent());
            }

            if (available) {
                if ("OFFLINE".equals(printer.status)) {
                    printer.status = "AVAILABLE";
                    clock.tick();
                    logEvent("Printer Online: " + pId + " (by " + clientId + ")");
                    broadcasts.add(new Message("PRINT_SERVER", pId + "|AVAILABLE", clock.sendEvent()));
                    schedulePendingJobs(broadcasts);
                }
                reply = new Message("PRINT_SERVER", "ONLINE|" + pId + " is " + printer.status, clock.sendEvent());
            } else {
                if ("PRINTING".equals(printer.status) && printer.activeJobId != null) {
                    PrintJob interrupted = jobsById.get(printer.activeJobId);
                    if (interrupted != null && "PRINTING".equals(interrupted.status)) {
                        interrupted.status = "QUEUED";
                        interrupted.assignedPrinter = null;
                        jobQueue.add(interrupted);
                        clock.tick();
                        logEvent("Job Requeued (Printer Offline): " + interrupted.jobId);
                    }
                    printer.activeJobId = null;
                }
                printer.status = "OFFLINE";
                clock.tick();
                logEvent("Printer Offline: " + pId + " (by " + clientId + ")");
                broadcasts.add(new Message("PRINT_SERVER", pId + "|OFFLINE", clock.sendEvent()));
                schedulePendingJobs(broadcasts);
                reply = new Message("PRINT_SERVER", "OFFLINE|" + pId + " marked unavailable", clock.sendEvent());
            }

            targets.addAll(clients.entrySet());
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
        return reply;
    }

    @Override
    public synchronized Message getQueueAndPrinters(int timestamp) throws RemoteException {
        clock.receiveEvent(timestamp);
        clock.tick();
        logEvent("Printer & Queue Status Requested");

        StringBuilder sb = new StringBuilder("Printers: ");
        for (PrinterState p : printers.values()) {
            sb.append(p.id).append("=").append(p.status);
            if (p.activeJobId != null) sb.append("(").append(p.activeJobId).append(")");
            sb.append("; ");
        }

        List<PrintJob> orderedQueue = new ArrayList<>(jobQueue);
        orderedQueue.sort(JOB_ORDER);
        sb.append("Queue: ");
        if (orderedQueue.isEmpty()) {
            sb.append("EMPTY");
        } else {
            for (PrintJob j : orderedQueue) {
                sb.append(j.jobId).append("[").append(j.clientId)
                  .append(",ts=").append(j.timestamp).append("] ");
            }
        }
        return new Message("PRINT_SERVER", sb.toString().trim(), clock.sendEvent());
    }

    @Override
    public void disconnectClient(String clientId, int timestamp) throws RemoteException {
        List<Map.Entry<String, PrinterClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();

        synchronized (this) {
            clock.receiveEvent(timestamp);
            cleanupClientInternal(clientId, "Client Disconnected", broadcasts);
            targets.addAll(clients.entrySet());
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
    }

    private void cleanupClientInternal(
            String clientId,
            String reason,
            List<Message> broadcasts) {

        if (!clients.containsKey(clientId)) {
            return;
        }
        clients.remove(clientId);
        clock.tick();
        logEvent(reason + ": " + clientId);

        for (PrintJob job : jobsById.values()) {
            if (job.clientId.equals(clientId)) {
                if ("QUEUED".equals(job.status)) {
                    jobQueue.remove(job);
                    job.status = "CANCELLED";
                    clock.tick();
                    logEvent("Queued Job Cancelled on Disconnect: " + job.jobId);
                } else if ("PRINTING".equals(job.status)) {
                    PrinterState p = printers.get(job.assignedPrinter);
                    if (p != null && !"OFFLINE".equals(p.status)) {
                        p.status = "AVAILABLE";
                        p.activeJobId = null;
                    }
                    job.status = "CANCELLED";
                    clock.tick();
                    logEvent("Printing Job Aborted on Disconnect: " + job.jobId);
                    broadcasts.add(new Message("PRINT_SERVER", job.jobId + "|ABORTED|" + clientId, clock.sendEvent()));
                }
            }
        }
        schedulePendingJobs(broadcasts);
    }

    private void broadcastUpdate(
            List<Map.Entry<String, PrinterClientCallback>> targets,
            Message update) {

        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, PrinterClientCallback> entry : targets) {
            try {
                entry.getValue().receiveJobUpdate(update);
            } catch (RemoteException e) {
                failed.add(entry.getKey());
            }
        }

        if (!failed.isEmpty()) {
            List<Message> followUps = new ArrayList<>();
            List<Map.Entry<String, PrinterClientCallback>> remaining = new ArrayList<>();
            synchronized (this) {
                for (String dead : failed) {
                    cleanupClientInternal(dead, "Client Failure Detected", followUps);
                }
                remaining.addAll(clients.entrySet());
            }
            for (Message m : followUps) {
                for (Map.Entry<String, PrinterClientCallback> entry : remaining) {
                    try {
                        entry.getValue().receiveJobUpdate(m);
                    } catch (RemoteException ignored) {
                    }
                }
            }
        }
    }

    @Override
    public synchronized List<Event> getPrintJobLog() throws RemoteException {
        clock.tick();
        logEvent("Print Job Log Requested");

        List<Event> sorted = new ArrayList<>(jobLog);
        sorted.sort(
                Comparator.comparingInt(Event::getTimestamp)
                          .thenComparing(Event::getProcessId)
                          .thenComparing(Event::getDescription)
        );
        return sorted;
    }
}
