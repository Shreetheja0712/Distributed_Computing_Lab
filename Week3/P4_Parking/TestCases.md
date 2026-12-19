# Problem 4 – Distributed Parking Space Allocation System: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start parking server | Run `java ParkingServer` | RMI Registry starts on port `1099` and `ParkingService` is bound with `S1`, `S2`, `S3`. | `ParkingServer` initialized `S1`, `S2`, `S3` (`PARKING_SERVER ts=1`) and bound `ParkingService`. | Pass |
| N02 | Register entry gates | Connect `Gate-1` and `Gate-2` via `ParkingClient` | Entry points initialize independent Lamport clocks and register callbacks. | `Gate-1` (`ts=4`) and `Gate-2` (`ts=6`) registered on `PARKING_SERVER`. | Pass |
| N03 | Allocate parking spaces | `Gate-1` parks `CAR-101` in `S1`; `Gate-2` parks `CAR-102` in `S2` and `CAR-103` in `S3` | Each space is allocated exclusively and availability updates are broadcast. | `S1`, `S2`, `S3` occupied cleanly (`ts=14, 20, 27`); broadcasts delivered to both gates. | Pass |
| N04 | Vehicle exit | `Gate-1` executes exit for `CAR-101` | `S1` is freed, availability broadcast is sent, and waiting requests are evaluated. | `PARKING_SERVER` logged `Vehicle Exited: CAR-101 freed S1 via Gate-1` (`ts=48`). | Pass |
| N05 | View event logs | `Gate-2` and `Gate-1` select option `4` | Gates display local event log and ordered server parking event log. | Both gates retrieved the ordered event log (`ts=1..61`). | Pass |

## 2. Simultaneous Requests & Conflict Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Full-lot / space conflict | `Gate-2` requests `S1` for `CAR-202` (`reqTs=31`) and `Gate-1` requests `AUTO` for `CAR-201` (`reqTs=30`) while all spaces are occupied | Neither vehicle double-occupies a space; both are queued with their Lamport timestamps. | `CAR-202` queued (`ts=34`) and `CAR-201` queued (`ts=38`); `S1..S3` remained intact. | Pass |
| C02 | Lamport-timestamp tie/order | `CAR-101` exits `S1` while `CAR-201 (reqTs=30)` and `CAR-202 (reqTs=31)` wait | Space `S1` is allocated to `CAR-201` (`reqTs=30 < 31`) even though `CAR-202` arrived at the server first. | `PARKING_SERVER` allocated `S1` to `CAR-201` (`ts=50`) and broadcast `S1\|OCCUPIED\|CAR-201\|Gate-1`. | Pass |

## 3. Invalid Operation & Disconnection Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Duplicate vehicle entry | `Gate-1` attempts to park `CAR-101` in `S2` while `CAR-101` is already in `S1` | Server rejects duplicate vehicle registration. | `PARKING_SERVER` logged `Duplicate Vehicle Rejected: CAR-101 already in S1` (`ts=43`) and returned `REJECTED`. | Pass |
| I02 | Invalid space / unparked exit | Request unknown space (e.g., `S9`) or exit unparked vehicle | Server rejects request without changing space occupancy. | `ParkingServiceImpl` validates `spaceOccupant` and `vehicleSpace`, returning `REJECTED`. | Pass |
| I03 | Entry point disconnection | `Gate-2` and `Gate-1` disconnect via option `5` | Server unregisters gate, removes pending requests from that gate, and logs disconnection. | `PARKING_SERVER` logged `Entry Point Disconnected: Gate-2` (`ts=60`) and `Gate-1` (`ts=63`). | Pass |
