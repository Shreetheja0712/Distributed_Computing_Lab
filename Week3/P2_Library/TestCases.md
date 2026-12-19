# Problem 2 – Distributed Library Book Reservation System: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start library server | Run `java LibraryServer` | RMI Registry starts on port `1099` and `LibraryService` is bound. | `LibraryServer` initialized `B001`, `B002`, `B003` (`LIB_SERVER ts=1`) and bound `LibraryService`. | Pass |
| N02 | Register branches | Connect `B1_Central` and `B2_North` | Branches register callbacks with independent Lamport clocks. | `B1_Central` (`ts=4`) and `B2_North` (`ts=6`) registered on `LIB_SERVER`. | Pass |
| N03 | Search catalog | `B1_Central` searches with blank query | Server returns all books and copy counts. | Returned `B001 (avail=1/1)`, `B002 (avail=2/2)`, `B003 (avail=1/1)`. | Pass |
| N04 | Reserve available book | `B1_Central` reserves `B001` for `U101` (`reqTs=11`) | `availableCopies` decrements to `0` and all branches are notified. | `LIB_SERVER` reserved `B001 -> U101@B1_Central` (`ts=14`) and broadcast `B001\|RESERVED\|B1_Central:U101\|avail=0`. | Pass |
| N05 | Issue and return book | `B1_Central` issues `B001` then returns `B001` | State moves `RESERVED -> ISSUED -> returned` and availability updates. | `Book Issued` logged at `ts=28`; `Book Returned` logged at `ts=34`. | Pass |
| N06 | Consistent history | Both branches select option `6` | Both branches view the identical deterministically ordered reservation history. | `B1_Central` and `B2_North` retrieved the identical ordered history (`ts=1..45`). | Pass |

## 2. Simultaneous Requests & Conflict Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Contention on single copy | `B2_North` requests `B001` for `U202` (`reqTs=17`) while `avail=0` | Server prevents duplicate allocation and queues `U202` in Lamport order. | `LIB_SERVER` logged `Conflict/Waitlisted: B001 for U202@B2_North` (`ts=20`) and returned `WAITLISTED`. | Pass |
| C02 | Automatic waitlist promotion | `U101@B1_Central` returns `B001` | Waitlisted request with lowest `(timestamp, branchId, userId)` is promoted and broadcast. | `LIB_SERVER` promoted `B001 -> U202@B2_North` (`ts=36`) and broadcast to both branches (`ts=38`). | Pass |

## 3. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Duplicate reservation | `B1_Central` requests `B001` for `U101` again while already `RESERVED` | Server rejects duplicate reservation. | `LIB_SERVER` logged `Duplicate Reservation Rejected` (`ts=23`) and returned `REJECTED\|Already RESERVED for U101`. | Pass |
| I02 | Invalid book ID / return | Request unknown book or return non-issued book | Server rejects operation without altering catalog. | `LibraryServiceImpl` checks catalog and active records, returning `REJECTED`. | Pass |
| I03 | Cancellation handling | Cancel an active reservation or waitlist entry | Server removes record, updates availability or promotes waitlisted entry. | `cancelReservation` handles both `RESERVED` records and waitlist entries, broadcasting updates. | Pass |
