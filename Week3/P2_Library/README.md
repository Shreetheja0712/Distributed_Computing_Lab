# Problem 2: Distributed Library Book Reservation System

## 1. Problem Description & Distributed Processes

This application implements a distributed library book reservation system using **Java RMI** and **Lamport Logical Clocks**. Multiple library branches interact with a central library server to search books, submit concurrent reservation requests, issue/return/cancel books, broadcast availability updates, and maintain a consistent reservation history.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `LIB_SERVER` (`LibraryServer` / `LibraryServiceImpl`) | Central Library Server | Hosts the RMI Registry (`1099`), manages the shared book catalog (`B001`, `B002`, `B003`), prevents duplicate copy allocation, orders waitlisted requests by `(lamportTimestamp, branchId, userId)`, broadcasts availability updates, and maintains `reservationHistory`. |
| `B1_Central`, `B2_North`, ... (`LibraryClient` + `ClientCallback`) | Library Branch Nodes | Maintain independent `LamportClock` instances, search the catalog, reserve/issue/return/cancel books on behalf of users, receive branch broadcasts, and record local event logs. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: LibraryService"]
    S["LibraryServer / LibraryServiceImpl\n(Process: LIB_SERVER)\nLamportClock + Catalog + Waitlists + History"]
    B1["LibraryClient (B1_Central)\nLamportClock(B1_Central)\nClientCallback"]
    B2["LibraryClient (B2_North)\nLamportClock(B2_North)\nClientCallback"]

    S -- "rebind(LibraryService)" --> RMI
    B1 -- "lookup(LibraryService)" --> RMI
    B2 -- "lookup(LibraryService)" --> RMI

    B1 -- "searchBooks / reserveBook / issueBook / returnBook / cancelReservation\n(Message + ts)" --> S
    B2 -- "searchBooks / reserveBook / issueBook / returnBook / cancelReservation\n(Message + ts)" --> S

    S -- "receiveAvailabilityUpdate(Message + ts)" --> B1
    S -- "receiveAvailabilityUpdate(Message + ts)" --> B2
```

---

## 3. State Transition Diagram for Book Copy Allocation

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE : Catalog Initialized (avail > 0)
    AVAILABLE --> RESERVED : reserveBook [avail > 0]
    RESERVED --> RESERVED : reserveBook [avail == 0 -> Waitlisted by (ts, branchId, userId)]
    RESERVED --> ISSUED : issueBook [valid branch & user]
    RESERVED --> AVAILABLE : cancelReservation [waitlist empty]
    RESERVED --> RESERVED : cancelReservation [waitlist non-empty -> promoted]
    ISSUED --> AVAILABLE : returnBook [waitlist empty]
    ISSUED --> RESERVED : returnBook [waitlist non-empty -> promoted]
```

---

## 4. Java RMI Interface Design

### `LibraryService` (Server Remote Interface)
- `void registerBranch(String branchId, LibraryClientCallback callback, int timestamp)` — Registers a branch client and callback.
- `Message searchBooks(String query, int timestamp)` — Searches catalog by book ID or title and returns available/waitlist counts.
- `Message reserveBook(Message request)` — Reserves a copy if `availableCopies > 0`, or waitlists in `(timestamp, branchId, userId)` order when `availableCopies == 0`.
- `Message issueBook(String branchId, String bookId, String userId, int timestamp)` — Transitions a `RESERVED` record to `ISSUED` and broadcasts update.
- `Message returnBook(String branchId, String bookId, String userId, int timestamp)` — Returns an `ISSUED` copy and promotes the earliest waitlisted request if present.
- `Message cancelReservation(String branchId, String bookId, String userId, int timestamp)` — Cancels a reservation/waitlist entry and updates availability.
- `List<Event> getReservationHistory()` — Returns the consistent server reservation history sorted by `(timestamp, processId, description)`.

### `LibraryClientCallback` (Client Remote Callback Interface)
- `void receiveAvailabilityUpdate(Message update)` — Receives branch broadcasts for `RESERVED`, `ISSUED`, `RETURNED`, and `CANCELLED` events.

---

## 5. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `LIB_SERVER` | Internal | `Library Catalog Initialized (B001, B002, B003)` |
| `4` | `LIB_SERVER` | Internal (post-receive) | `Branch Registered: B1_Central` |
| `6` | `LIB_SERVER` | Internal (post-receive) | `Branch Registered: B2_North` |
| `8` | `LIB_SERVER` | Internal | `Book Search: ''` |
| `11` | `B1_Central` | Send | `Reservation Request Sent: B001 for U101` |
| `14` | `LIB_SERVER` | Internal | `Book Reserved: B001 -> U101@B1_Central (avail=0, reqTs=11)` |
| `17` | `B2_North` | Send | `Reservation Request Sent: B001 for U202` |
| `20` | `LIB_SERVER` | Internal | `Conflict/Waitlisted: B001 for U202@B2_North (reqTs=17)` |
| `23` | `LIB_SERVER` | Internal | `Duplicate Reservation Rejected: B001 for U101@B1_Central` |
| `28` | `LIB_SERVER` | Internal | `Book Issued: B001 -> U101@B1_Central` |
| `34` | `LIB_SERVER` | Internal | `Book Returned: B001 by U101@B1_Central (avail=1)` |
| `36` | `LIB_SERVER` | Internal | `Waitlisted Reservation Promoted: B001 -> U202@B2_North (reqTs=17)` |
| `41` | `LIB_SERVER` | Internal | `Book Issued: B001 -> U202@B2_North` |

---

## 6. Causal vs. Concurrent Events Demonstration

- **Causal Chain:** `B1_Central: Reservation Request Sent (ts=11)` → `LIB_SERVER: Book Reserved (ts=14)` → `LIB_SERVER: Broadcast (ts=15)` → `B2_North: Availability Update Received (ts=16)` → `B2_North: Reservation Request Sent (ts=17)`.
- **Conflict & Waitlist Resolution:** `B001` had only `1` copy. Once reserved by `U101@B1_Central` (`avail=0`), `U202@B2_North`'s request (`reqTs=17`) could not duplicate-allocate the copy and was waitlisted (`ts=20`). Upon `U101`'s return (`ts=34`), `U202@B2_North` was promoted (`ts=36`) and broadcast to both branches (`ts=38`).
