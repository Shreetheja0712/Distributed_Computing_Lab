import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class LabServiceImpl extends UnicastRemoteObject
        implements LabService {

    private final LamportClock clock = new LamportClock("LAB_SERVER");
    private final Map<String, LabClientCallback> students = new LinkedHashMap<>();
    private final Map<String, String> resourceOwner = new LinkedHashMap<>();
    private final Map<String, PriorityQueue<ResourceRequest>> waitQueues = new LinkedHashMap<>();
    private final List<Event> allocationLog = new ArrayList<>();

    private static class ResourceRequest {
        final String studentId;
        final String resourceId;
        final int priority;
        final int timestamp;

        ResourceRequest(String studentId, String resourceId, int priority, int timestamp) {
            this.studentId = studentId;
            this.resourceId = resourceId;
            this.priority = priority;
            this.timestamp = timestamp;
        }
    }

    private static final Comparator<ResourceRequest> REQUEST_ORDER =
            Comparator.comparingInt((ResourceRequest r) -> r.priority)
                      .thenComparingInt(r -> r.timestamp)
                      .thenComparing(r -> r.studentId);

    public LabServiceImpl() throws RemoteException {
        super();

        String[] initialResources = {"PC-1", "PC-2", "PRINTER-1", "SCANNER-1"};
        for (String res : initialResources) {
            resourceOwner.put(res, null);
            waitQueues.put(res, new PriorityQueue<>(REQUEST_ORDER));
        }

        clock.tick();
        logEvent("Lab Resources Initialized (PC-1, PC-2, PRINTER-1, SCANNER-1)");
    }

    private void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        allocationLog.add(event);
        System.out.println(event);
    }

    @Override
    public synchronized void registerStudent(
            String studentId,
            LabClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        if (studentId == null || studentId.trim().isEmpty()) {
            throw new RemoteException("Invalid student ID.");
        }
        if (students.containsKey(studentId)) {
            throw new RemoteException("Student already registered: " + studentId);
        }

        students.put(studentId, callback);
        clock.tick();
        logEvent("Student Registered: " + studentId);
    }

    @Override
    public synchronized Message getResources(int timestamp) throws RemoteException {
        clock.receiveEvent(timestamp);
        clock.tick();
        logEvent("Resource Status Requested");

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : resourceOwner.entrySet()) {
            String res = entry.getKey();
            String owner = entry.getValue();
            int queued = waitQueues.get(res).size();
            if (sb.length() > 0) sb.append(";");
            sb.append(res).append("=")
              .append(owner == null ? "AVAILABLE" : "ALLOCATED(" + owner + ")")
              .append("[queue=").append(queued).append("]");
        }

        return new Message("LAB_SERVER", sb.toString(), clock.sendEvent());
    }

    @Override
    public Message requestResource(Message request) throws RemoteException {
        String studentId = request.getSenderId();
        int reqTs = request.getTimestamp();
        List<Map.Entry<String, LabClientCallback>> targets = new ArrayList<>();
        Message broadcastMsg = null;
        Message reply;

        synchronized (this) {
            clock.receiveEvent(reqTs);

            if (!students.containsKey(studentId)) {
                clock.tick();
                logEvent("Invalid Request (Unregistered): " + studentId);
                return new Message("LAB_SERVER", "REJECTED|Student not registered", clock.sendEvent());
            }

            String[] parts = request.getContent().split("\\|", 2);
            if (parts.length != 2) {
                clock.tick();
                logEvent("Invalid Request Format: " + studentId);
                return new Message("LAB_SERVER", "REJECTED|Use format resourceId|priority", clock.sendEvent());
            }

            String resourceId = parts[0].trim().toUpperCase();
            int priority;
            try {
                priority = Integer.parseInt(parts[1].trim());
                if (priority < 1 || priority > 3) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException e) {
                clock.tick();
                logEvent("Invalid Priority by " + studentId + ": " + parts[1]);
                return new Message("LAB_SERVER", "REJECTED|Priority must be 1 (HIGH), 2 (NORMAL), or 3 (LOW)", clock.sendEvent());
            }

            if (!resourceOwner.containsKey(resourceId)) {
                clock.tick();
                logEvent("Invalid Resource Requested by " + studentId + ": " + resourceId);
                return new Message("LAB_SERVER", "REJECTED|Unknown resource: " + resourceId, clock.sendEvent());
            }

            String currentOwner = resourceOwner.get(resourceId);
            if (studentId.equals(currentOwner)) {
                clock.tick();
                logEvent("Duplicate Hold Request: " + studentId + " already holds " + resourceId);
                return new Message("LAB_SERVER", "REJECTED|You already hold " + resourceId, clock.sendEvent());
            }

            PriorityQueue<ResourceRequest> queue = waitQueues.get(resourceId);
            for (ResourceRequest queued : queue) {
                if (queued.studentId.equals(studentId)) {
                    clock.tick();
                    logEvent("Duplicate Queue Request: " + studentId + " for " + resourceId);
                    return new Message("LAB_SERVER", "REJECTED|Already queued for " + resourceId, clock.sendEvent());
                }
            }

            clock.tick();
            logEvent("Resource Requested: " + studentId + " -> " + resourceId
                    + " (prio=" + priority + ", reqTs=" + reqTs + ")");

            if (currentOwner == null && queue.isEmpty()) {
                resourceOwner.put(resourceId, studentId);
                clock.tick();
                logEvent("Resource Allocated: " + resourceId + " -> " + studentId
                        + " (prio=" + priority + ", reqTs=" + reqTs + ")");

                targets.addAll(students.entrySet());
                broadcastMsg = new Message(
                        "LAB_SERVER",
                        resourceId + "|ALLOCATED|" + studentId,
                        clock.sendEvent()
                );
                reply = new Message(
                        "LAB_SERVER",
                        "ALLOCATED|" + resourceId + " assigned to " + studentId,
                        clock.sendEvent()
                );
            } else {
                queue.add(new ResourceRequest(studentId, resourceId, priority, reqTs));
                clock.tick();
                logEvent("Request Queued (Conflict): " + studentId + " for " + resourceId
                        + " (prio=" + priority + ", reqTs=" + reqTs + ", heldBy=" + currentOwner + ")");
                reply = new Message(
                        "LAB_SERVER",
                        "QUEUED|" + resourceId + " is held by " + currentOwner
                                + "; queued at prio=" + priority + ", ts=" + reqTs,
                        clock.sendEvent()
                );
            }
        }

        if (broadcastMsg != null) {
            broadcastUpdate(targets, broadcastMsg);
        }
        return reply;
    }

    @Override
    public Message releaseResource(String studentId, String resourceId, int timestamp)
            throws RemoteException {

        List<Map.Entry<String, LabClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);

            if (!students.containsKey(studentId)) {
                return new Message("LAB_SERVER", "REJECTED|Student not registered", clock.sendEvent());
            }

            String res = resourceId == null ? "" : resourceId.trim().toUpperCase();
            if (!resourceOwner.containsKey(res)) {
                clock.tick();
                logEvent("Invalid Release (Unknown Resource): " + studentId + " -> " + res);
                return new Message("LAB_SERVER", "REJECTED|Unknown resource: " + res, clock.sendEvent());
            }

            if (!studentId.equals(resourceOwner.get(res))) {
                clock.tick();
                logEvent("Invalid Release (Not Owner): " + studentId + " -> " + res);
                return new Message("LAB_SERVER", "REJECTED|You do not hold " + res, clock.sendEvent());
            }

            resourceOwner.put(res, null);
            clock.tick();
            logEvent("Resource Released: " + res + " by " + studentId);

            targets.addAll(students.entrySet());
            broadcasts.add(new Message("LAB_SERVER", res + "|AVAILABLE|NONE", clock.sendEvent()));

            String nextInfo = allocateNextFromQueue(res, broadcasts);
            String msg = "RELEASED|" + res + " released" + (nextInfo != null ? "; " + nextInfo : "");
            reply = new Message("LAB_SERVER", msg, clock.sendEvent());
        }

        for (Message b : broadcasts) {
            broadcastUpdate(targets, b);
        }
        return reply;
    }

    private String allocateNextFromQueue(String resourceId, List<Message> broadcasts) {
        PriorityQueue<ResourceRequest> queue = waitQueues.get(resourceId);
        while (queue != null && !queue.isEmpty()) {
            ResourceRequest next = queue.poll();
            if (!students.containsKey(next.studentId)) {
                continue;
            }
            resourceOwner.put(resourceId, next.studentId);
            clock.tick();
            logEvent("Queued Request Allocated: " + resourceId + " -> " + next.studentId
                    + " (prio=" + next.priority + ", reqTs=" + next.timestamp + ")");
            broadcasts.add(new Message(
                    "LAB_SERVER",
                    resourceId + "|ALLOCATED|" + next.studentId,
                    clock.sendEvent()
            ));
            return "allocated to " + next.studentId
                    + " (prio=" + next.priority + ", reqTs=" + next.timestamp + ")";
        }
        return null;
    }

    @Override
    public void disconnectStudent(String studentId, int timestamp) throws RemoteException {
        List<Map.Entry<String, LabClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();

        synchronized (this) {
            clock.receiveEvent(timestamp);
            cleanupStudentInternal(studentId, "Student Disconnected", broadcasts);
            targets.addAll(students.entrySet());
        }

        for (Message b : broadcasts) {
            broadcastUpdate(targets, b);
        }
    }

    private void cleanupStudentInternal(
            String studentId,
            String reason,
            List<Message> broadcasts) {

        if (!students.containsKey(studentId)) {
            return;
        }
        students.remove(studentId);
        clock.tick();
        logEvent(reason + ": " + studentId);

        for (PriorityQueue<ResourceRequest> q : waitQueues.values()) {
            q.removeIf(r -> r.studentId.equals(studentId));
        }

        for (Map.Entry<String, String> entry : resourceOwner.entrySet()) {
            if (studentId.equals(entry.getValue())) {
                String res = entry.getKey();
                resourceOwner.put(res, null);
                clock.tick();
                logEvent("Auto-Released on Disconnect: " + res + " from " + studentId);
                broadcasts.add(new Message("LAB_SERVER", res + "|AVAILABLE|NONE", clock.sendEvent()));
                allocateNextFromQueue(res, broadcasts);
            }
        }
    }

    private void broadcastUpdate(
            List<Map.Entry<String, LabClientCallback>> targets,
            Message update) {

        List<String> failedStudents = new ArrayList<>();
        for (Map.Entry<String, LabClientCallback> entry : targets) {
            try {
                entry.getValue().receiveResourceUpdate(update);
            } catch (RemoteException e) {
                failedStudents.add(entry.getKey());
            }
        }

        if (!failedStudents.isEmpty()) {
            List<Message> followUps = new ArrayList<>();
            List<Map.Entry<String, LabClientCallback>> remaining = new ArrayList<>();
            synchronized (this) {
                for (String dead : failedStudents) {
                    cleanupStudentInternal(dead, "Client Failure Detected", followUps);
                }
                remaining.addAll(students.entrySet());
            }
            for (Message b : followUps) {
                for (Map.Entry<String, LabClientCallback> entry : remaining) {
                    try {
                        entry.getValue().receiveResourceUpdate(b);
                    } catch (RemoteException ignored) {
                    }
                }
            }
        }
    }

    @Override
    public synchronized List<Event> getAllocationLog() throws RemoteException {
        clock.tick();
        logEvent("Allocation Log Requested");

        List<Event> sorted = new ArrayList<>(allocationLog);
        sorted.sort(
                Comparator.comparingInt(Event::getTimestamp)
                          .thenComparing(Event::getProcessId)
                          .thenComparing(Event::getDescription)
        );
        return sorted;
    }
}
