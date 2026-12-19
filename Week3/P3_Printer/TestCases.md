# Problem 3 – Distributed Printer Scheduling System: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start printer server | Run `java PrinterServer` | RMI Registry starts on port `1099` and `PrinterService` is bound. | `PrinterServer` initialized `PRINTER-1` and `PRINTER-2` (`PRINT_SERVER ts=1`) and bound `PrinterService`. | Pass |
| N02 | Register print clients | Connect `C1` and `C2` via `PrinterClient` | Clients initialize independent Lamport clocks and register callbacks. | `C1` (`ts=4`) and `C2` (`ts=6`) registered on `PRINT_SERVER`. | Pass |
| N03 | Submit & allocate job | `C1` submits `Report.pdf\|5` (`reqTs=12`) while `PRINTER-1` is `AVAILABLE` | Job is queued and immediately allocated to `PRINTER-1`. | `JOB-1` queued (`ts=14`) and allocated to `PRINTER-1` (`ts=15`); broadcast sent to all clients. | Pass |
| N04 | Complete print job | `C1` completes `JOB-1` (`ts=36`) | `JOB-1` transitions to `COMPLETED`, freeing `PRINTER-1` to schedule next queued job. | `JOB-1` completed (`ts=42`) and `JOB-3` (`reqTs=19`) was immediately allocated to `PRINTER-1` (`ts=44`). | Pass |
| N05 | View print job log | `C2` and `C1` select option `6` | Clients display local event logs and ordered server print-job log. | Both clients retrieved the full ordered server log (`ts=1..64`). | Pass |

## 2. Simultaneous Requests, Queuing & Printer Unavailability Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Printer unavailability | `C1` marks `PRINTER-2` offline (`false`) | Jobs submitted while only `PRINTER-1` is busy wait in the Lamport queue. | `PRINTER-2` marked `OFFLINE` (`ts=8`); `JOB-2` (`C2, ts=18`) and `JOB-3` (`C1, ts=19`) remained `QUEUED`. | Pass |
| C02 | Lamport-ordered allocation | `C2` brings `PRINTER-2` back online (`true`) | Earliest-timestamp queued job (`JOB-2, reqTs=18`) is scheduled ahead of `JOB-3 (reqTs=19)`. | `PRINTER-2` allocated `JOB-2` at `ts=33`, leaving `JOB-3` next in queue. | Pass |

## 3. Invalid Operation & Disconnection Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Cancel nonexistent job | `C1` attempts to cancel `JOB-99` | Server rejects cancellation and logs invalid request. | `PRINT_SERVER` logged `Invalid Cancel Request: JOB-99 by C1` (`ts=50`) and returned `REJECTED\|Job not found for client`. | Pass |
| I02 | Invalid job / page count | Submit non-positive page count or wrong format | Server rejects job without queueing. | `PrinterServiceImpl.submitPrintJob` validates format and `pages > 0`, returning `REJECTED`. | Pass |
| I03 | Client disconnection | `C2` and `C1` exit via option `7` | Server cleans up client, aborts/cancels any owned jobs, frees printers, and logs disconnection. | `PRINT_SERVER` logged `Client Disconnected: C2` (`ts=59`) and `Client Disconnected: C1` (`ts=67`). | Pass |
