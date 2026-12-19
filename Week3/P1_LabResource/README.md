# Problem 1: Distributed Computer Laboratory Resource Allocation

## 1. Problem Description & Distributed Processes

This application implements a distributed computer laboratory resource allocation system using **Java RMI** and **Lamport Logical Clocks**. Multiple students access shared laboratory resources (`PC-1`, `PC-2`, `PRINTER-1`, `SCANNER-1`) concurrently through independent clients while ensuring exclusive allocation and priority + Lamport-timestamp ordering of competing requests.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `LAB_SERVER` (`LabServer` / `LabServiceImpl`) | Central Resource Coordinator | Hosts the RMI Registry (`1099`), tracks resource ownership (`AVAILABLE` / `ALLOCATED`), maintains per-resource priority queues ordered by `(priority, lamportTimestamp, studentId)`, handles client disconnections, broadcasts updates, and logs events. |
| `S1`, `S2`, `S3`, ... (`LabClient` + `ClientCallback`) | Student Client Nodes | Maintain independent `LamportClock` instances, request and release resources with priority (`1=HIGH, 2=NORMAL, 3=LOW`), receive live allocation broadcasts, and record local event logs. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: LabService"]
    S["LabServer / LabServiceImpl\n(Process: LAB_SERVER)\nLamportClock + PriorityQueues + AllocationLog"]
    C1["LabClient (S1)\nLamportClock(S1)\nClientCallback"]
    C2["LabClient (S2)\nLamportClock(S2)\nClientCallback"]
    C3["LabClient (S3)\nLamportClock(S3)\nClientCallback"]

    S -- "rebind(LabService)" --> RMI
    C1 -- "lookup(LabService)" --> RMI
    C2 -- "lookup(LabService)" --> RMI
    C3 -- "lookup(LabService)" --> RMI

    C1 -- "requestResource / releaseResource\n(Message + ts)" --> S
    C2 -- "requestResource / releaseResource\n(Message + ts)" --> S
    C3 -- "requestResource / releaseResource\n(Message + ts)" --> S

    S -- "receiveResourceUpdate(Message + ts)" --> C1
    S -- "receiveResourceUpdate(Message + ts)" --> C2
    S -- "receiveResourceUpdate(Message + ts)" --> C3
```

---

## 3. State Transition Diagram for Resource Allocation

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE : Server Initialized
    AVAILABLE --> ALLOCATED : requestResource [free & queue empty]
    ALLOCATED --> ALLOCATED : requestResource [busy -> queued by (priority, ts, studentId)]
    ALLOCATED --> AVAILABLE : releaseResource / disconnectStudent [queue empty]
    ALLOCATED --> ALLOCATED : releaseResource / disconnectStudent [next request polled from queue]
```

---

## 4. Java RMI Interface Design

### `LabService` (Server Remote Interface)
- `void registerStudent(String studentId, LabClientCallback callback, int timestamp)` — Registers a student client and callback; updates server Lamport clock.
- `Message getResources(int timestamp)` — Returns current allocation state and queue depth for all lab resources.
- `Message requestResource(Message request)` — Parses `resourceId|priority`; allocates immediately if free, or queues in `(priority, timestamp, studentId)` order if busy.
- `Message releaseResource(String studentId, String resourceId, int timestamp)` — Releases a held resource and allocates the next queued request if waiting.
- `void disconnectStudent(String studentId, int timestamp)` — Unregisters the student, clears waiting requests, and auto-releases held resources.
- `List<Event> getAllocationLog()` — Returns the allocation log sorted deterministically by `(timestamp, processId, description)`.

### `LabClientCallback` (Client Remote Callback Interface)
- `void receiveResourceUpdate(Message update)` — Receives resource allocation/availability broadcasts and updates the client's Lamport clock.

---

## 5. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `LAB_SERVER` | Internal | `Lab Resources Initialized (PC-1, PC-2, PRINTER-1, SCANNER-1)` |
| `4` | `LAB_SERVER` | Internal (post-receive) | `Student Registered: S1` |
| `6` | `LAB_SERVER` | Internal (post-receive) | `Student Registered: S3` |
| `11` | `S1` | Send | `Resource Request Sent: PC-1 (prio=2)` |
| `14` | `LAB_SERVER` | Internal | `Resource Allocated: PC-1 -> S1 (prio=2, reqTs=11)` |
| `17` | `S3` | Send | `Resource Request Sent: PC-1 (prio=1)` |
| `20` | `LAB_SERVER` | Internal | `Request Queued (Conflict): S3 for PC-1 (prio=1, reqTs=17, heldBy=S1)` |
| `3` | `S2` | Send | `Resource Request Sent: PC-1 (prio=2)` |
| `26` | `LAB_SERVER` | Internal | `Request Queued (Conflict): S2 for PC-1 (prio=2, reqTs=3, heldBy=S1)` |
| `29` | `LAB_SERVER` | Internal | `Invalid Resource Requested by S1: PC-99` |
| `34` | `LAB_SERVER` | Internal | `Invalid Release (Not Owner): S1 -> PC-2` |
| `39` | `LAB_SERVER` | Internal | `Resource Released: PC-1 by S1` |
| `41` | `LAB_SERVER` | Internal | `Queued Request Allocated: PC-1 -> S3 (prio=1, reqTs=17)` |
| `46` | `LAB_SERVER` | Internal | `Student Disconnected: S3` |
| `47` | `LAB_SERVER` | Internal | `Auto-Released on Disconnect: PC-1 from S3` |
| `49` | `LAB_SERVER` | Internal | `Queued Request Allocated: PC-1 -> S2 (prio=2, reqTs=3)` |
| `59` | `LAB_SERVER` | Internal | `Resource Released: PC-1 by S2` |

---

## 6. Causal vs. Concurrent Events Demonstration

- **Causal Chain:** `S1: Resource Request Sent: PC-1 (prio=2) (ts=11)` → `LAB_SERVER: Resource Allocated: PC-1 -> S1 (ts=14)` → `LAB_SERVER: Broadcast (ts=15)` → `S3: Resource Update Received (ts=16)` → `S3: Resource Request Sent (ts=17)`. Each causal hop satisfies `C(a) < C(b)`.
- **Concurrent / Competing Requests:** `S3` (`prio=1, reqTs=17`) and `S2` (`prio=2, reqTs=3`) both requested `PC-1` while `S1` held it. Despite `S2` having a lower Lamport timestamp (`3 < 17`), `S3` had higher priority (`1 < 2`), so on `S1`'s release (`ts=39`), `PC-1` was allocated to `S3` first (`ts=41`), and only after `S3` disconnected (`ts=46`) was `PC-1` auto-released (`ts=47`) and allocated to `S2` (`ts=49`).
