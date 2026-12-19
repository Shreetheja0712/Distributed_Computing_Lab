# Problem 3: Distributed Printer Scheduling System

## 1. Problem Description & Distributed Processes

This application implements a distributed printer scheduling system using **Java RMI** and **Lamport Logical Clocks**. Multiple client nodes submit print jobs to shared network printers (`PRINTER-1`, `PRINTER-2`), maintain a Lamport-ordered distributed print queue, handle printer unavailability and client disconnections, support job completion and cancellation, and maintain a global print-job event log.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `PRINT_SERVER` (`PrinterServer` / `PrinterServiceImpl`) | Central Print Scheduler | Hosts the RMI Registry (`1099`), manages `PRINTER-1` and `PRINTER-2` states (`AVAILABLE`, `PRINTING`, `OFFLINE`), orders queued print jobs by `(lamportTimestamp, clientId, jobId)`, handles job completion/cancellation and client disconnections, broadcasts updates, and maintains `jobLog`. |
| `C1`, `C2`, ... (`PrinterClient` + `ClientCallback`) | Client Nodes | Maintain independent `LamportClock` instances, submit/complete/cancel print jobs, toggle printer availability, inspect queue state, receive job broadcasts, and record local event logs. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: PrinterService"]
    S["PrinterServer / PrinterServiceImpl\n(Process: PRINT_SERVER)\nLamportClock + JobPriorityQueue + Printers"]
    C1["PrinterClient (C1)\nLamportClock(C1)\nClientCallback"]
    C2["PrinterClient (C2)\nLamportClock(C2)\nClientCallback"]

    S -- "rebind(PrinterService)" --> RMI
    C1 -- "lookup(PrinterService)" --> RMI
    C2 -- "lookup(PrinterService)" --> RMI

    C1 -- "submitPrintJob / completeJob / cancelJob / setPrinterAvailability\n(Message + ts)" --> S
    C2 -- "submitPrintJob / completeJob / cancelJob / setPrinterAvailability\n(Message + ts)" --> S

    S -- "receiveJobUpdate(Message + ts)" --> C1
    S -- "receiveJobUpdate(Message + ts)" --> C2
```

---

## 3. State Transition Diagram for Print Jobs & Printers

```mermaid
stateDiagram-v2
    [*] --> QUEUED : submitPrintJob
    QUEUED --> PRINTING : schedulePendingJobs [printer AVAILABLE, earliest (ts, clientId, jobId)]
    PRINTING --> COMPLETED : completeJob [frees printer -> schedules next]
    QUEUED --> CANCELLED : cancelJob / disconnectClient
    PRINTING --> CANCELLED : cancelJob / disconnectClient [frees printer]
    PRINTING --> QUEUED : setPrinterAvailability(false) [printer goes OFFLINE]
```

---

## 4. Java RMI Interface Design

### `PrinterService` (Server Remote Interface)
- `void registerClient(String clientId, PrinterClientCallback callback, int timestamp)` — Registers a print client and callback.
- `Message submitPrintJob(Message request)` — Parses `docName|pages`, assigns a job ID, queues in Lamport order, and schedules immediately if a printer is free.
- `Message completeJob(String clientId, String jobId, int timestamp)` — Marks a printing job `COMPLETED`, frees the printer, and schedules the next queued job.
- `Message cancelJob(String clientId, String jobId, int timestamp)` — Cancels a `QUEUED` or `PRINTING` job and reschedules if a printer was freed.
- `Message setPrinterAvailability(String clientId, String printerId, boolean available, int timestamp)` — Marks a printer `OFFLINE` (requeueing any interrupted job) or `AVAILABLE` (scheduling queued jobs).
- `Message getQueueAndPrinters(int timestamp)` — Returns current printer states and the Lamport-ordered pending queue.
- `void disconnectClient(String clientId, int timestamp)` — Cancels pending/printing jobs of the disconnected client and reschedules remaining jobs.
- `List<Event> getPrintJobLog()` — Returns the print-job event log sorted by `(timestamp, processId, description)`.

### `PrinterClientCallback` (Client Remote Callback Interface)
- `void receiveJobUpdate(Message update)` — Receives printer/job state broadcasts (`PRINTING`, `COMPLETED`, `CANCELLED`, `OFFLINE`, `AVAILABLE`) and updates the client's Lamport clock.

---

## 5. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `PRINT_SERVER` | Internal | `Print Scheduler Initialized (PRINTER-1, PRINTER-2)` |
| `4` | `PRINT_SERVER` | Internal (post-receive) | `Print Client Registered: C1` |
| `6` | `PRINT_SERVER` | Internal (post-receive) | `Print Client Registered: C2` |
| `8` | `PRINT_SERVER` | Internal | `Printer Offline: PRINTER-2 (by C1)` |
| `14` | `PRINT_SERVER` | Internal | `Print Job Queued: JOB-1 (Report.pdf, 5p) by C1 (reqTs=12)` |
| `15` | `PRINT_SERVER` | Internal | `Printer Allocated: PRINTER-1 -> JOB-1 (C1, reqTs=12)` |
| `20` | `PRINT_SERVER` | Internal | `Print Job Queued: JOB-2 (Slides.pptx, 10p) by C2 (reqTs=18)` |
| `23` | `PRINT_SERVER` | Internal | `Print Job Queued: JOB-3 (Notes.txt, 2p) by C1 (reqTs=19)` |
| `31` | `PRINT_SERVER` | Internal | `Printer Online: PRINTER-2 (by C2)` |
| `33` | `PRINT_SERVER` | Internal | `Printer Allocated: PRINTER-2 -> JOB-2 (C2, reqTs=18)` |
| `42` | `PRINT_SERVER` | Internal | `Print Job Completed: JOB-1 on PRINTER-1 by C1` |
| `44` | `PRINT_SERVER` | Internal | `Printer Allocated: PRINTER-1 -> JOB-3 (C1, reqTs=19)` |
| `50` | `PRINT_SERVER` | Internal | `Invalid Cancel Request: JOB-99 by C1` |
| `53` | `PRINT_SERVER` | Internal | `Print Job Completed: JOB-2 on PRINTER-2 by C2` |
| `61` | `PRINT_SERVER` | Internal | `Print Job Completed: JOB-3 on PRINTER-1 by C1` |

---

## 6. Causal vs. Concurrent Events & Lamport Scheduling

- **Causal Chain:** `C1: Print Job Submitted: Report.pdf (ts=12)` → `PRINT_SERVER: Printer Allocated: PRINTER-1 -> JOB-1 (ts=15)` → `C1: Job Update Received (ts=17)` → `C1: Complete Job Requested: JOB-1 (ts=36)` → `PRINT_SERVER: Print Job Completed (ts=42)`.
- **Lamport Queue Ordering:** With `PRINTER-2` offline and `PRINTER-1` busy with `JOB-1`, `C2` submitted `JOB-2` (`reqTs=18`) and `C1` submitted `JOB-3` (`reqTs=19`). The queue maintained `[JOB-2(ts=18), JOB-3(ts=19)]`. When `PRINTER-2` came online (`ts=31`), `JOB-2` was allocated first (`ts=33`), and when `JOB-1` completed (`ts=42`), `JOB-3` was allocated to `PRINTER-1` (`ts=44`).
