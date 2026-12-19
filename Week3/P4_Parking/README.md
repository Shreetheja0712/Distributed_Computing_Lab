# Problem 4: Distributed Parking Space Allocation System

## 1. Problem Description & Distributed Processes

This application implements a distributed parking space allocation system using **Java RMI** and **Lamport Logical Clocks**. Multiple facility entry points (`Gate-1`, `Gate-2`) operate as independent clients communicating with a central parking server to process vehicle entry/exit, prevent duplicate space allocation, order simultaneous requests by Lamport timestamp, broadcast availability updates, and maintain an ordered event log.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `PARKING_SERVER` (`ParkingServer` / `ParkingServiceImpl`) | Central Parking Coordinator | Hosts the RMI Registry (`1099`), manages spaces `S1`, `S2`, `S3` (`AVAILABLE` / `OCCUPIED`), orders competing requests by `(lamportTimestamp, gateId, vehicleId)`, handles entry/exit and gate disconnections, broadcasts updates, and logs events. |
| `Gate-1`, `Gate-2`, ... (`ParkingClient` + `ClientCallback`) | Entry Point Clients | Maintain independent `LamportClock` instances, submit vehicle entry (`vehicleId\|spaceId` or `AUTO`) and exit requests, query parking availability, receive gate broadcasts, and record local event logs. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: ParkingService"]
    S["ParkingServer / ParkingServiceImpl\n(Process: PARKING_SERVER)\nLamportClock + Spaces(S1..S3) + WaitQueues"]
    G1["ParkingClient (Gate-1)\nLamportClock(Gate-1)\nClientCallback"]
    G2["ParkingClient (Gate-2)\nLamportClock(Gate-2)\nClientCallback"]

    S -- "rebind(ParkingService)" --> RMI
    G1 -- "lookup(ParkingService)" --> RMI
    G2 -- "lookup(ParkingService)" --> RMI

    G1 -- "requestParking / exitParking / getParkingStatus\n(Message + ts)" --> S
    G2 -- "requestParking / exitParking / getParkingStatus\n(Message + ts)" --> S

    S -- "receiveAvailabilityUpdate(Message + ts)" --> G1
    S -- "receiveAvailabilityUpdate(Message + ts)" --> G2
```

---

## 3. State Transition Diagram for Parking Space Allocation

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE : Facility Initialized (S1, S2, S3)
    AVAILABLE --> OCCUPIED : requestParking [free & queue empty]
    OCCUPIED --> OCCUPIED : requestParking [full -> queued by (ts, gateId, vehicleId)]
    OCCUPIED --> AVAILABLE : exitParking [no waiting vehicles]
    OCCUPIED --> OCCUPIED : exitParking [earliest (ts, gateId, vehicleId) promoted]
```

---

## 4. Java RMI Interface Design

### `ParkingService` (Server Remote Interface)
- `void registerEntryPoint(String gateId, ParkingClientCallback callback, int timestamp)` — Registers an entry gate client and callback.
- `Message getParkingStatus(int timestamp)` — Returns occupancy status of `S1`, `S2`, `S3` and total available count.
- `Message requestParking(Message request)` — Parses `vehicleId|spaceId` (or `AUTO`), rejects duplicate parked/queued vehicles, allocates free space, or queues in `(timestamp, gateId, vehicleId)` order.
- `Message exitParking(String gateId, String vehicleId, int timestamp)` — Frees the occupied space, broadcasts availability, and allocates the space to the earliest-Lamport-timestamp queued vehicle if waiting.
- `void disconnectEntryPoint(String gateId, int timestamp)` — Unregisters the gate and clears any pending queued requests from that gate.
- `List<Event> getEventLog()` — Returns the distributed parking event log sorted by `(timestamp, processId, description)`.

### `ParkingClientCallback` (Client Remote Callback Interface)
- `void receiveAvailabilityUpdate(Message update)` — Receives space occupancy/availability broadcasts and updates the entry point's Lamport clock.

---

## 5. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `PARKING_SERVER` | Internal | `Parking Facility Initialized (Spaces: S1, S2, S3)` |
| `4` | `PARKING_SERVER` | Internal (post-receive) | `Entry Point Registered: Gate-1` |
| `6` | `PARKING_SERVER` | Internal (post-receive) | `Entry Point Registered: Gate-2` |
| `13` | `PARKING_SERVER` | Internal (post-receive) | `Parking Requested: CAR-101 -> S1 via Gate-1 (reqTs=11)` |
| `14` | `PARKING_SERVER` | Internal | `Vehicle Entered: CAR-101 -> S1 via Gate-1 (reqTs=11)` |
| `19` | `PARKING_SERVER` | Internal (post-receive) | `Parking Requested: CAR-102 -> S2 via Gate-2 (reqTs=17)` |
| `20` | `PARKING_SERVER` | Internal | `Vehicle Entered: CAR-102 -> S2 via Gate-2 (reqTs=17)` |
| `26` | `PARKING_SERVER` | Internal (post-receive) | `Parking Requested: CAR-103 -> S3 via Gate-2 (reqTs=24)` |
| `27` | `PARKING_SERVER` | Internal | `Vehicle Entered: CAR-103 -> S3 via Gate-2 (reqTs=24)` |
| `33` | `PARKING_SERVER` | Internal (post-receive) | `Parking Requested: CAR-202 -> S1 via Gate-2 (reqTs=31)` |
| `34` | `PARKING_SERVER` | Internal | `Parking Conflict/Queued: CAR-202 for S1 via Gate-2 (reqTs=31)` |
| `37` | `PARKING_SERVER` | Internal (post-receive) | `Parking Requested: CAR-201 -> AUTO via Gate-1 (reqTs=30)` |
| `38` | `PARKING_SERVER` | Internal | `Parking Conflict/Queued: CAR-201 for AUTO via Gate-1 (reqTs=30)` |
| `43` | `PARKING_SERVER` | Internal | `Duplicate Vehicle Rejected: CAR-101 already in S1` |
| `48` | `PARKING_SERVER` | Internal | `Vehicle Exited: CAR-101 freed S1 via Gate-1` |
| `50` | `PARKING_SERVER` | Internal | `Queued Vehicle Entered: CAR-201 -> S1 via Gate-1 (reqTs=30, auto)` |

---

## 6. Causal vs. Concurrent Events & Lamport Ordering Demonstration

- **Causal Chain:** `Gate-1: Parking Request Sent: CAR-101 -> S1 (ts=11)` → `PARKING_SERVER: Vehicle Entered (ts=14)` → `PARKING_SERVER: Broadcast (ts=15)` → `Gate-2: Parking Update Received (ts=16)` → `Gate-2: Parking Request Sent: CAR-102 -> S2 (ts=17)`.
- **Lamport Ordering Over Arrival Order:** `Gate-2` submitted `CAR-202 -> S1` at `reqTs=31` (received by server at `ts=33`), whereas `Gate-1` submitted `CAR-201 -> AUTO` at `reqTs=30` (received by server later at `ts=37`). When `CAR-101` exited `S1` (`ts=48`), the server compared Lamport timestamps (`30 < 31`) and allocated `S1` to **`CAR-201`** (`ts=50`), proving logical-clock ordering rather than physical arrival order.
