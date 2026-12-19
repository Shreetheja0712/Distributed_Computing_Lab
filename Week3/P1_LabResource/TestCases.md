# Problem 1 – Distributed Computer Laboratory Resource Allocation: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start lab server | Run `java LabServer` | RMI Registry starts on port `1099` and `LabService` is bound with `PC-1`, `PC-2`, `PRINTER-1`, `SCANNER-1`. | `LabServer` bound `LabService` and logged initialization at `LAB_SERVER ts=1`. | Pass |
| N02 | Register students | Connect `S1`, `S2`, and `S3` via `LabClient` | Each student initializes an independent `LamportClock` and registers its callback. | `S1` (`ts=4`), `S3` (`ts=6`), and `S2` (`ts=23`) registered cleanly. | Pass |
| N03 | View lab resources | `S1` selects option `1` | Server returns availability and queue counts for all resources. | Returned `PC-1=AVAILABLE[queue=0];PC-2=AVAILABLE[queue=0];PRINTER-1=AVAILABLE[queue=0];SCANNER-1=AVAILABLE[queue=0]`. | Pass |
| N04 | Exclusive resource allocation | `S1` requests `PC-1` with priority `2` (`reqTs=11`) | `PC-1` is allocated exclusively to `S1` and broadcast to connected clients. | `LAB_SERVER` logged `Resource Allocated: PC-1 -> S1` (`ts=14`) and broadcast `PC-1\|ALLOCATED\|S1`. | Pass |
| N05 | Release resource | `S1` releases `PC-1` | `PC-1` is released and broadcast as `AVAILABLE`. | `LAB_SERVER` logged `Resource Released: PC-1 by S1` (`ts=39`) and broadcast `PC-1\|AVAILABLE\|NONE`. | Pass |
| N06 | View allocation log | `S3` and `S1` select option `4` | Client displays local log and ordered server allocation log. | Both clients displayed all server allocation events sorted by `(timestamp, processId, description)`. | Pass |

## 2. Simultaneous Requests & Resource Conflict Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Exclusive access conflict | `S3` (`prio=1, reqTs=17`) and `S2` (`prio=2, reqTs=3`) request `PC-1` while held by `S1` | Both requests are queued instead of allowing double allocation. | `S3` queued at `ts=20` and `S2` queued at `ts=26`; `PC-1` remained exclusively held by `S1`. | Pass |
| C02 | Priority + Lamport ordering | `S1` releases `PC-1` while `S3` (`prio=1`) and `S2` (`prio=2`) wait | Higher priority (`1`) is allocated before lower priority (`2`), with ties broken by Lamport timestamp. | `LAB_SERVER` allocated `PC-1` to `S3` first (`ts=41`), then to `S2` (`ts=49`) after `S3` exited. | Pass |

## 3. Invalid Operation & Disconnection Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Unknown resource ID | `S1` requests `PC-99` (`prio=1`) | Server rejects request without changing allocations. | `LAB_SERVER` logged `Invalid Resource Requested by S1: PC-99` (`ts=29`) and returned `REJECTED\|Unknown resource: PC-99`. | Pass |
| I02 | Release unowned resource | `S1` attempts to release `PC-2` (not held by `S1`) | Server rejects release request. | `LAB_SERVER` logged `Invalid Release (Not Owner): S1 -> PC-2` (`ts=34`) and returned `REJECTED\|You do not hold PC-2`. | Pass |
| I03 | Disconnection auto-release | `S3` selects option `5` (Exit) while holding `PC-1` | Server auto-releases `PC-1` and allocates it to next queued student `S2`. | `LAB_SERVER` logged `Auto-Released on Disconnect: PC-1 from S3` (`ts=47`) and allocated `PC-1 -> S2` (`ts=49`). | Pass |
