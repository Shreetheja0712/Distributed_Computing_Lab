import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class LibraryServiceImpl extends UnicastRemoteObject
        implements LibraryService {

    private final LamportClock clock = new LamportClock("LIB_SERVER");
    private final Map<String, LibraryClientCallback> branches = new LinkedHashMap<>();
    private final Map<String, Book> catalog = new LinkedHashMap<>();
    private final List<ReservationRecord> activeRecords = new ArrayList<>();
    private final Map<String, PriorityQueue<WaitlistRequest>> waitlists = new LinkedHashMap<>();
    private final List<Event> reservationHistory = new ArrayList<>();

    private static class Book {
        final String id;
        final String title;
        final int totalCopies;
        int availableCopies;

        Book(String id, String title, int totalCopies) {
            this.id = id;
            this.title = title;
            this.totalCopies = totalCopies;
            this.availableCopies = totalCopies;
        }
    }

    private static class ReservationRecord {
        final String bookId;
        final String branchId;
        final String userId;
        final int timestamp;
        String state; // RESERVED, ISSUED

        ReservationRecord(String bookId, String branchId, String userId, int timestamp, String state) {
            this.bookId = bookId;
            this.branchId = branchId;
            this.userId = userId;
            this.timestamp = timestamp;
            this.state = state;
        }
    }

    private static class WaitlistRequest {
        final String bookId;
        final String branchId;
        final String userId;
        final int timestamp;

        WaitlistRequest(String bookId, String branchId, String userId, int timestamp) {
            this.bookId = bookId;
            this.branchId = branchId;
            this.userId = userId;
            this.timestamp = timestamp;
        }
    }

    private static final Comparator<WaitlistRequest> WAITLIST_ORDER =
            Comparator.comparingInt((WaitlistRequest w) -> w.timestamp)
                      .thenComparing(w -> w.branchId)
                      .thenComparing(w -> w.userId);

    public LibraryServiceImpl() throws RemoteException {
        super();

        addBook("B001", "Distributed Systems", 1);
        addBook("B002", "Operating Systems", 2);
        addBook("B003", "Computer Networks", 1);

        clock.tick();
        logEvent("Library Catalog Initialized (B001, B002, B003)");
    }

    private void addBook(String id, String title, int copies) {
        catalog.put(id, new Book(id, title, copies));
        waitlists.put(id, new PriorityQueue<>(WAITLIST_ORDER));
    }

    private void logEvent(String description) {
        Event event = new Event(clock.getProcessId(), description, clock.getClock());
        reservationHistory.add(event);
        System.out.println(event);
    }

    @Override
    public synchronized void registerBranch(
            String branchId,
            LibraryClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        if (branchId == null || branchId.trim().isEmpty()) {
            throw new RemoteException("Invalid branch ID.");
        }
        if (branches.containsKey(branchId)) {
            throw new RemoteException("Branch already registered: " + branchId);
        }

        branches.put(branchId, callback);
        clock.tick();
        logEvent("Branch Registered: " + branchId);
    }

    @Override
    public synchronized Message searchBooks(String query, int timestamp) throws RemoteException {
        clock.receiveEvent(timestamp);
        clock.tick();
        String q = query == null ? "" : query.trim().toLowerCase();
        logEvent("Book Search: '" + q + "'");

        StringBuilder sb = new StringBuilder();
        for (Book b : catalog.values()) {
            if (q.isEmpty() || b.id.toLowerCase().contains(q) || b.title.toLowerCase().contains(q)) {
                if (sb.length() > 0) sb.append(";");
                sb.append(b.id).append(" - ").append(b.title)
                  .append(" (avail=").append(b.availableCopies).append("/").append(b.totalCopies)
                  .append(", wait=").append(waitlists.get(b.id).size()).append(")");
            }
        }
        if (sb.length() == 0) {
            sb.append("No matching books found");
        }
        return new Message("LIB_SERVER", sb.toString(), clock.sendEvent());
    }

    @Override
    public Message reserveBook(Message request) throws RemoteException {
        String branchId = request.getSenderId();
        int reqTs = request.getTimestamp();
        List<LibraryClientCallback> targets = new ArrayList<>();
        Message broadcastMsg = null;
        Message reply;

        synchronized (this) {
            clock.receiveEvent(reqTs);

            if (!branches.containsKey(branchId)) {
                clock.tick();
                logEvent("Invalid Reservation (Unregistered Branch): " + branchId);
                return new Message("LIB_SERVER", "REJECTED|Branch not registered", clock.sendEvent());
            }

            String[] parts = request.getContent().split("\\|", 2);
            if (parts.length != 2 || parts[1].trim().isEmpty()) {
                clock.tick();
                logEvent("Invalid Reservation Format from " + branchId);
                return new Message("LIB_SERVER", "REJECTED|Use format bookId|userId", clock.sendEvent());
            }

            String bookId = parts[0].trim().toUpperCase();
            String userId = parts[1].trim();
            Book book = catalog.get(bookId);

            if (book == null) {
                clock.tick();
                logEvent("Invalid Book ID Requested: " + bookId + " by " + branchId);
                return new Message("LIB_SERVER", "REJECTED|Unknown book ID: " + bookId, clock.sendEvent());
            }

            for (ReservationRecord rec : activeRecords) {
                if (rec.bookId.equals(bookId) && rec.branchId.equals(branchId) && rec.userId.equals(userId)) {
                    clock.tick();
                    logEvent("Duplicate Reservation Rejected: " + bookId + " for " + userId + "@" + branchId);
                    return new Message("LIB_SERVER", "REJECTED|Already " + rec.state + " for " + userId, clock.sendEvent());
                }
            }

            for (WaitlistRequest w : waitlists.get(bookId)) {
                if (w.branchId.equals(branchId) && w.userId.equals(userId)) {
                    clock.tick();
                    logEvent("Duplicate Waitlist Rejected: " + bookId + " for " + userId + "@" + branchId);
                    return new Message("LIB_SERVER", "REJECTED|Already waitlisted for " + bookId, clock.sendEvent());
                }
            }

            clock.tick();
            logEvent("Reservation Requested: " + bookId + " by " + userId + "@" + branchId + " (reqTs=" + reqTs + ")");

            if (book.availableCopies > 0) {
                book.availableCopies--;
                activeRecords.add(new ReservationRecord(bookId, branchId, userId, reqTs, "RESERVED"));

                clock.tick();
                logEvent("Book Reserved: " + bookId + " -> " + userId + "@" + branchId
                        + " (avail=" + book.availableCopies + ", reqTs=" + reqTs + ")");

                targets.addAll(branches.values());
                broadcastMsg = new Message(
                        "LIB_SERVER",
                        bookId + "|RESERVED|" + branchId + ":" + userId + "|avail=" + book.availableCopies,
                        clock.sendEvent()
                );
                reply = new Message(
                        "LIB_SERVER",
                        "RESERVED|" + bookId + " reserved for " + userId + " (avail=" + book.availableCopies + ")",
                        clock.sendEvent()
                );
            } else {
                waitlists.get(bookId).add(new WaitlistRequest(bookId, branchId, userId, reqTs));
                clock.tick();
                logEvent("Conflict/Waitlisted: " + bookId + " for " + userId + "@" + branchId + " (reqTs=" + reqTs + ")");
                reply = new Message(
                        "LIB_SERVER",
                        "WAITLISTED|" + bookId + " has 0 copies available; queued at ts=" + reqTs,
                        clock.sendEvent()
                );
            }
        }

        if (broadcastMsg != null) {
            broadcast(targets, broadcastMsg);
        }
        return reply;
    }

    @Override
    public Message issueBook(String branchId, String bookId, String userId, int timestamp)
            throws RemoteException {

        List<LibraryClientCallback> targets = new ArrayList<>();
        Message broadcastMsg = null;
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            String bId = bookId == null ? "" : bookId.trim().toUpperCase();
            String uId = userId == null ? "" : userId.trim();

            if (!branches.containsKey(branchId)) {
                return new Message("LIB_SERVER", "REJECTED|Branch not registered", clock.sendEvent());
            }

            ReservationRecord found = findRecord(bId, branchId, uId, "RESERVED");
            if (found == null) {
                clock.tick();
                logEvent("Invalid Issue Rejected: " + bId + " for " + uId + "@" + branchId);
                return new Message("LIB_SERVER", "REJECTED|No active reservation found", clock.sendEvent());
            }

            found.state = "ISSUED";
            clock.tick();
            logEvent("Book Issued: " + bId + " -> " + uId + "@" + branchId);

            targets.addAll(branches.values());
            broadcastMsg = new Message(
                    "LIB_SERVER",
                    bId + "|ISSUED|" + branchId + ":" + uId + "|avail=" + catalog.get(bId).availableCopies,
                    clock.sendEvent()
            );
            reply = new Message("LIB_SERVER", "ISSUED|" + bId + " issued to " + uId, clock.sendEvent());
        }

        if (broadcastMsg != null) {
            broadcast(targets, broadcastMsg);
        }
        return reply;
    }

    @Override
    public Message returnBook(String branchId, String bookId, String userId, int timestamp)
            throws RemoteException {

        List<LibraryClientCallback> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            String bId = bookId == null ? "" : bookId.trim().toUpperCase();
            String uId = userId == null ? "" : userId.trim();

            if (!branches.containsKey(branchId)) {
                return new Message("LIB_SERVER", "REJECTED|Branch not registered", clock.sendEvent());
            }

            ReservationRecord found = findRecord(bId, branchId, uId, "ISSUED");
            if (found == null) {
                clock.tick();
                logEvent("Invalid Return Rejected: " + bId + " by " + uId + "@" + branchId);
                return new Message("LIB_SERVER", "REJECTED|No issued record found", clock.sendEvent());
            }

            activeRecords.remove(found);
            Book book = catalog.get(bId);
            book.availableCopies++;

            clock.tick();
            logEvent("Book Returned: " + bId + " by " + uId + "@" + branchId
                    + " (avail=" + book.availableCopies + ")");

            targets.addAll(branches.values());
            broadcasts.add(new Message(
                    "LIB_SERVER",
                    bId + "|RETURNED|" + branchId + ":" + uId + "|avail=" + book.availableCopies,
                    clock.sendEvent()
            ));

            String promoted = promoteNextWaitlisted(bId, broadcasts);
            reply = new Message(
                    "LIB_SERVER",
                    "RETURNED|" + bId + " returned" + (promoted != null ? "; " + promoted : ""),
                    clock.sendEvent()
            );
        }

        for (Message m : broadcasts) {
            broadcast(targets, m);
        }
        return reply;
    }

    @Override
    public Message cancelReservation(String branchId, String bookId, String userId, int timestamp)
            throws RemoteException {

        List<LibraryClientCallback> targets = new ArrayList<>();
        List<Message> broadcasts = new ArrayList<>();
        Message reply;

        synchronized (this) {
            clock.receiveEvent(timestamp);
            String bId = bookId == null ? "" : bookId.trim().toUpperCase();
            String uId = userId == null ? "" : userId.trim();

            if (!branches.containsKey(branchId)) {
                return new Message("LIB_SERVER", "REJECTED|Branch not registered", clock.sendEvent());
            }

            ReservationRecord found = findRecord(bId, branchId, uId, "RESERVED");
            if (found != null) {
                activeRecords.remove(found);
                Book book = catalog.get(bId);
                book.availableCopies++;

                clock.tick();
                logEvent("Reservation Cancelled: " + bId + " by " + uId + "@" + branchId
                        + " (avail=" + book.availableCopies + ")");

                targets.addAll(branches.values());
                broadcasts.add(new Message(
                        "LIB_SERVER",
                        bId + "|CANCELLED|" + branchId + ":" + uId + "|avail=" + book.availableCopies,
                        clock.sendEvent()
                ));

                String promoted = promoteNextWaitlisted(bId, broadcasts);
                reply = new Message(
                        "LIB_SERVER",
                        "CANCELLED|Reservation cancelled" + (promoted != null ? "; " + promoted : ""),
                        clock.sendEvent()
                );
            } else {
                PriorityQueue<WaitlistRequest> q = waitlists.get(bId);
                boolean removedWait = q != null && q.removeIf(w -> w.branchId.equals(branchId) && w.userId.equals(uId));
                if (removedWait) {
                    clock.tick();
                    logEvent("Waitlist Cancelled: " + bId + " by " + uId + "@" + branchId);
                    reply = new Message("LIB_SERVER", "CANCELLED|Removed from waitlist for " + bId, clock.sendEvent());
                } else {
                    clock.tick();
                    logEvent("Invalid Cancel Rejected: " + bId + " by " + uId + "@" + branchId);
                    reply = new Message("LIB_SERVER", "REJECTED|No matching reservation found", clock.sendEvent());
                }
            }
        }

        for (Message m : broadcasts) {
            broadcast(targets, m);
        }
        return reply;
    }

    private String promoteNextWaitlisted(String bookId, List<Message> broadcasts) {
        Book book = catalog.get(bookId);
        PriorityQueue<WaitlistRequest> q = waitlists.get(bookId);
        if (book != null && q != null && !q.isEmpty() && book.availableCopies > 0) {
            WaitlistRequest next = q.poll();
            book.availableCopies--;
            activeRecords.add(new ReservationRecord(bookId, next.branchId, next.userId, next.timestamp, "RESERVED"));
            clock.tick();
            logEvent("Waitlisted Reservation Promoted: " + bookId + " -> "
                    + next.userId + "@" + next.branchId + " (reqTs=" + next.timestamp + ")");
            broadcasts.add(new Message(
                    "LIB_SERVER",
                    bookId + "|RESERVED|" + next.branchId + ":" + next.userId + "|avail=" + book.availableCopies,
                    clock.sendEvent()
            ));
            return "promoted waitlisted " + next.userId + "@" + next.branchId + " (reqTs=" + next.timestamp + ")";
        }
        return null;
    }

    private ReservationRecord findRecord(String bookId, String branchId, String userId, String state) {
        for (ReservationRecord rec : activeRecords) {
            if (rec.bookId.equals(bookId)
                    && rec.branchId.equals(branchId)
                    && rec.userId.equals(userId)
                    && rec.state.equals(state)) {
                return rec;
            }
        }
        return null;
    }

    private void broadcast(List<LibraryClientCallback> targets, Message update) {
        for (LibraryClientCallback cb : targets) {
            try {
                cb.receiveAvailabilityUpdate(update);
            } catch (RemoteException e) {
                System.out.println("Unable to notify one library branch.");
            }
        }
    }

    @Override
    public synchronized List<Event> getReservationHistory() throws RemoteException {
        clock.tick();
        logEvent("Reservation History Requested");

        List<Event> sorted = new ArrayList<>(reservationHistory);
        sorted.sort(
                Comparator.comparingInt(Event::getTimestamp)
                          .thenComparing(Event::getProcessId)
                          .thenComparing(Event::getDescription)
        );
        return sorted;
    }
}
