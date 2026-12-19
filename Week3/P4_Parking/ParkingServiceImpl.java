import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class ParkingServiceImpl extends UnicastRemoteObject
        implements ParkingService {

    private final LamportClock clock = new LamportClock("PARKING_SERVER");
    private final Map<String, ParkingClientCallback> entryPoints = new LinkedHashMap<>();
    private final Map<String, String> spaceOccupant = new LinkedHashMap<>(); // spaceId -> vehicleId or null
    private final Map<String, String> vehicleSpace = new LinkedHashMap<>();  // vehicleId -> spaceId
    private final Map<String, PriorityQueue<ParkingRequest>> spaceWaitQueues = new LinkedHashMap<>();
    private final PriorityQueue<ParkingRequest> autoWaitQueue;
    private final List<Event> eventLog = new ArrayList<>();

    private static class ParkingRequest {
        final String gateId;
        final String vehicleId;
        final String spaceId; // S1..S3 or AUTO
        final int timestamp;

        ParkingRequest(String gateId, String vehicleId, String spaceId, int timestamp) {
            this.gateId = gateId;
            this.vehicleId = vehicleId;
            this.spaceId = spaceId;
            this.timestamp = timestamp;
        }
    }

    private static final Comparator<ParkingRequest> REQUEST_ORDER =
            Comparator.comparingInt((ParkingRequest r) -> r.timestamp)
                      .thenComparing(r -> r.gateId)
                      .thenComparing(r -> r.vehicleId);

    public ParkingServiceImpl() throws RemoteException {
        super();
        this.autoWaitQueue = new PriorityQueue<>(REQUEST_ORDER);

        String[] spaces = {"S1", "S2", "S3"};
        for (String s : spaces) {
            spaceOccupant.put(s, null);
            spaceWaitQueues.put(s, new PriorityQueue<>(REQUEST_ORDER));
        }

        clock.tick();
        logEvent("Parking Facility Initialized (Spaces: S1, S2, S3)");
    }

    private void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        eventLog.add(event);
        System.out.println(event);
    }

    @Override
    public synchronized void registerEntryPoint(
            String gateId,
            ParkingClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);
        if (gateId == null || gateId.trim().isEmpty()) {
            throw new RemoteException("Invalid entry point ID.");
        }
        if (entryPoints.containsKey(gateId)) {
            throw new RemoteException("Entry point already registered: " + gateId);
        }

        entryPoints.put(gateId, callback);
        clock.tick();
        logEvent("Entry Point Registered: " + gateId);
    }

    @Override
    public synchronized Message getParkingStatus(int timestamp) throws RemoteException {
        clock.receiveEvent(timestamp);
        clock.tick();
        logEvent("Parking Status Requested");

        StringBuilder sb = new StringBuilder();
        int availableCount = 0;
        for (Map.Entry<String, String> entry : spaceOccupant.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            String occ = entry.getValue();
            if (occ == null) {
                availableCount++;
                sb.append(entry.getKey()).append("=AVAILABLE");
            } else {
                sb.append(entry.getKey()).append("=OCCUPIED(").append(occ).append(")");
            }
        }
        sb.append(" | Available=").append(availableCount).append("/").append(spaceOccupant.size());
        return new Message("PARKING_SERVER", sb.toString(), clock.sendEvent());
    }

    @Override
    public Message requestParking(Message request) throws RemoteException {
        String gateId = request.getSenderId();
        int reqTs = request.getTimestamp();
        List<Map.Entry<String, ParkingClientCallback>> targets = new ArrayList<>();
        Message broadcastMsg = null;
        Message reply;

        synchronized (this) {
            clock.receiveEvent(reqTs);

            if (!entryPoints.containsKey(gateId)) {
                clock.tick();
                logEvent("Invalid Entry Request (Unregistered Gate): " + gateId);
                return new Message("PARKING_SERVER", "REJECTED|Entry point not registered", clock.sendEvent());
            }

            String[] parts = request.getContent().split("\\|", 2);
            if (parts.length != 2 || parts[0].trim().isEmpty()) {
                clock.tick();
                logEvent("Invalid Parking Format from " + gateId);
                return new Message("PARKING_SERVER", "REJECTED|Use format vehicleId|spaceId(or AUTO)", clock.sendEvent());
            }

            String vehicleId = parts[0].trim().toUpperCase();
            String targetSpace = parts[1].trim().toUpperCase();

            if (vehicleSpace.containsKey(vehicleId)) {
                clock.tick();
                logEvent("Duplicate Vehicle Rejected: " + vehicleId + " already in " + vehicleSpace.get(vehicleId));
                return new Message("PARKING_SERVER", "REJECTED|Vehicle " + vehicleId + " already parked in "
                        + vehicleSpace.get(vehicleId), clock.sendEvent());
            }

            if (isVehicleQueued(vehicleId)) {
                clock.tick();
                logEvent("Duplicate Queue Request Rejected: " + vehicleId);
                return new Message("PARKING_SERVER", "REJECTED|Vehicle " + vehicleId + " already queued", clock.sendEvent());
            }

            if (!"AUTO".equals(targetSpace) && !spaceOccupant.containsKey(targetSpace)) {
                clock.tick();
                logEvent("Invalid Space Requested: " + targetSpace + " by " + vehicleId + "@" + gateId);
                return new Message("PARKING_SERVER", "REJECTED|Unknown parking space: " + targetSpace, clock.sendEvent());
            }

            clock.tick();
            logEvent("Parking Requested: " + vehicleId + " -> " + targetSpace
                    + " via " + gateId + " (reqTs=" + reqTs + ")");

            String assignedSpace = null;
            if ("AUTO".equals(targetSpace)) {
                for (Map.Entry<String, String> entry : spaceOccupant.entrySet()) {
                    if (entry.getValue() == null && spaceWaitQueues.get(entry.getKey()).isEmpty()) {
                        assignedSpace = entry.getKey();
                        break;
                    }
                }
            } else if (spaceOccupant.get(targetSpace) == null && spaceWaitQueues.get(targetSpace).isEmpty()) {
                assignedSpace = targetSpace;
            }

            if (assignedSpace != null) {
                spaceOccupant.put(assignedSpace, vehicleId);
                vehicleSpace.put(vehicleId, assignedSpace);

                clock.tick();
                logEvent("Vehicle Entered: " + vehicleId + " -> " + assignedSpace
                        + " via " + gateId + " (reqTs=" + reqTs + ")");

                targets.addAll(entryPoints.entrySet());
                broadcastMsg = new Message(
                        "PARKING_SERVER",
                        assignedSpace + "|OCCUPIED|" + vehicleId + "|" + gateId,
                        clock.sendEvent()
                );
                reply = new Message(
                        "PARKING_SERVER",
                        "ALLOCATED|" + vehicleId + " parked in " + assignedSpace + " (reqTs=" + reqTs + ")",
                        clock.sendEvent()
                );
            } else {
                ParkingRequest queuedReq = new ParkingRequest(gateId, vehicleId, targetSpace, reqTs);
                if ("AUTO".equals(targetSpace)) {
                    autoWaitQueue.add(queuedReq);
                } else {
                    spaceWaitQueues.get(targetSpace).add(queuedReq);
                }
                clock.tick();
                logEvent("Parking Conflict/Queued: " + vehicleId + " for " + targetSpace
                        + " via " + gateId + " (reqTs=" + reqTs + ")");
                reply = new Message(
                        "PARKING_SERVER",
                        "QUEUED|" + targetSpace + " unavailable; queued at ts=" + reqTs,
                        clock.sendEvent()
                );
            }
        }

        if (broadcastMsg != null) {
            broadcastUpdate(targets, broadcastMsg);
        }
        return reply;
    }

    private boolean isVehicleQueued(String vehicleId) {
        for (ParkingRequest r : autoWaitQueue) {
            if (r.vehicleId.equals(vehicleId)) return true;
        }
        for (PriorityQueue<ParkingRequest> q : spaceWaitQueues.values()) {
            for (ParkingRequest r : q) {
                if (r.vehicleId.equals(vehicleId)) return true;
            }
        }
        return false;
    }

    @Override
    public Message exitParking(String gateId, String vehicleId, int timestamp) throws RemoteException {
        List<Map.Entry<String, ParkingClientCallback>> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);

            if (!entryPoints.containsKey(gateId)) {
                return new Message("PARKING_SERVER", "REJECTED|Entry point not registered", clock.sendEvent());
            }

            String vId = vehicleId == null ? "" : vehicleId.trim().toUpperCase();
            String spaceId = vehicleSpace.remove(vId);
            if (spaceId == null) {
                clock.tick();
                logEvent("Invalid Exit Rejected: " + vId + " via " + gateId);
                return new Message("PARKING_SERVER", "REJECTED|Vehicle " + vId + " is not currently parked", clock.sendEvent());
            }

            spaceOccupant.put(spaceId, null);
            clock.tick();
            logEvent("Vehicle Exited: " + vId + " freed " + spaceId + " via " + gateId);

            targets.addAll(entryPoints.entrySet());
            broadcasts.add(new Message(
                    "PARKING_SERVER",
                    spaceId + "|AVAILABLE|NONE|" + gateId,
                    clock.sendEvent()
            ));

            String promoted = allocateNextWaiting(spaceId, broadcasts);
            reply = new Message(
                    "PARKING_SERVER",
                    "EXITED|" + vId + " exited " + spaceId + (promoted != null ? "; " + promoted : ""),
                    clock.sendEvent()
            );
        }

        for (Message m : broadcasts) {
            broadcastUpdate(targets, m);
        }
        return reply;
    }

    private String allocateNextWaiting(String spaceId, List<Message> broadcasts) {
        PriorityQueue<ParkingRequest> specificQ = spaceWaitQueues.get(spaceId);
        ParkingRequest nextSpecific = peekValid(specificQ);
        ParkingRequest nextAuto = peekValid(autoWaitQueue);

        ParkingRequest chosen = null;
        boolean fromSpecific = false;
        if (nextSpecific != null && nextAuto != null) {
            if (REQUEST_ORDER.compare(nextSpecific, nextAuto) <= 0) {
                chosen = specificQ.poll();
                fromSpecific = true;
            } else {
                chosen = autoWaitQueue.poll();
            }
        } else if (nextSpecific != null) {
            chosen = specificQ.poll();
            fromSpecific = true;
        } else if (nextAuto != null) {
            chosen = autoWaitQueue.poll();
        }

        if (chosen == null) {
            return null;
        }

        spaceOccupant.put(spaceId, chosen.vehicleId);
        vehicleSpace.put(chosen.vehicleId, spaceId);

        clock.tick();
        logEvent("Queued Vehicle Entered: " + chosen.vehicleId + " -> " + spaceId
                + " via " + chosen.gateId + " (reqTs=" + chosen.timestamp
                + (fromSpecific ? ", specific" : ", auto") + ")");
        broadcasts.add(new Message(
                "PARKING_SERVER",
                spaceId + "|OCCUPIED|" + chosen.vehicleId + "|" + chosen.gateId,
                clock.sendEvent()
        ));
        return "allocated " + spaceId + " to queued " + chosen.vehicleId + " (reqTs=" + chosen.timestamp + ")";
    }

    private ParkingRequest peekValid(PriorityQueue<ParkingRequest> queue) {
        while (queue != null && !queue.isEmpty()) {
            ParkingRequest top = queue.peek();
            if (!entryPoints.containsKey(top.gateId) || vehicleSpace.containsKey(top.vehicleId)) {
                queue.poll();
            } else {
                return top;
            }
        }
        return null;
    }

    @Override
    public void disconnectEntryPoint(String gateId, int timestamp) throws RemoteException {
        synchronized (this) {
            clock.receiveEvent(timestamp);
            cleanupGateInternal(gateId, "Entry Point Disconnected");
        }
    }

    private void cleanupGateInternal(String gateId, String reason) {
        if (!entryPoints.containsKey(gateId)) {
            return;
        }
        entryPoints.remove(gateId);
        autoWaitQueue.removeIf(r -> r.gateId.equals(gateId));
        for (PriorityQueue<ParkingRequest> q : spaceWaitQueues.values()) {
            q.removeIf(r -> r.gateId.equals(gateId));
        }
        clock.tick();
        logEvent(reason + ": " + gateId);
    }

    private void broadcastUpdate(
            List<Map.Entry<String, ParkingClientCallback>> targets,
            Message update) {

        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, ParkingClientCallback> entry : targets) {
            try {
                entry.getValue().receiveAvailabilityUpdate(update);
            } catch (RemoteException e) {
                failed.add(entry.getKey());
            }
        }

        if (!failed.isEmpty()) {
            synchronized (this) {
                for (String deadGate : failed) {
                    cleanupGateInternal(deadGate, "Entry Point Failure Detected");
                }
            }
        }
    }

    @Override
    public synchronized List<Event> getEventLog() throws RemoteException {
        clock.tick();
        logEvent("Parking Event Log Requested");

        List<Event> sorted = new ArrayList<>(eventLog);
        sorted.sort(
                Comparator.comparingInt(Event::getTimestamp)
                          .thenComparing(Event::getProcessId)
                          .thenComparing(Event::getDescription)
        );
        return sorted;
    }
}
