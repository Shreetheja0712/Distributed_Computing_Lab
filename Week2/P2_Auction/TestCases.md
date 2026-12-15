# Problem 2 – Distributed Online Auction: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start auction server | Run `java AuctionServer` | RMI Registry starts on port `1099` and `AuctionService` is bound with starting price `20000.0`. | `AuctionServer` started RMI Registry on port `1099`, initialized `AUCTION_SERVER` clock (`1`), and bound `AuctionService`. | Pass |
| N02 | Register bidders | Start `AuctionClient` for `B1` and `B2` | Bidders initialize independent Lamport clocks and register callbacks via `joinAuction`. | `B2` and `B1` joined (`AUCTION_SERVER` `ts=4`, `ts=6`) and fetched initial status (`Laptop \| 20000.0 \| NONE \| true`). | Pass |
| N03 | Place valid higher bid | `B2` bids `22000` (`ts=11`), then `B1` bids `25000` (`ts=14`) and `30000` (`ts=24`) | Server accepts each higher bid, updates `highestBid`/`highestBidder`, and broadcasts updates. | `highestBid` updated to `22000.0 (B2)`, `25000.0 (B1)`, and `30000.0 (B1)`; both clients received `[LIVE UPDATE]` callbacks. | Pass |
| N04 | Check auction status | Client selects option `2` (`getAuctionStatus`) | Client displays item name, highest bid, highest bidder, and active status. | `B1` (`ts=38`) and `B2` (`ts=41`) displayed `Laptop`, `Rs. 30000.0`, `B1`, `true`. | Pass |
| N05 | View event logs | Client selects option `4` | Client prints local `eventLog` and ordered `getServerEventLog()`. | `B2` displayed all local events (`1..41`) and server events (`1..39`) sorted by `(timestamp, processId)`. | Pass |
| N06 | End auction and declare winner | `B1` selects option `3` (`endAuction`) | Server marks `auctionActive = false`, declares `B1` winner (`30000.0`), and broadcasts result. | `AUCTION_SERVER` logged `Winner: B1 \| Winning Bid: 30000.0` (`ts=43`) and notified `B1` via `receiveAuctionResult` (`ts=45`). | Pass |

## 2. Concurrent Event & Tie-Breaking Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Simultaneous equal-amount bids | `B1` and `B2` both submit `30000` at Lamport `ts=24` | Server evaluates deterministic tie-breaker `(timestamp, bidderId)` and accepts only the winner. | `AUCTION_SERVER` accepted `B1` (`ts=24`) and evaluated `Tie-Breaker Evaluated: B2 (ts=24) vs B1 (ts=24)` (`ts=32`), rejecting `B2` (`"REJECTED\|Tie-breaker lost to B1 (ts=24)"`). | Pass |
| C02 | Concurrent bid broadcasts | `B1` (`25000`) and `B2` (`22000`) bid concurrently | `synchronized (this)` serializes state updates while callbacks execute outside the lock without deadlock. | Both clients received live updates for both `B2` (`22000.0`) and `B1` (`25000.0`) with consistent Lamport clock updates. | Pass |
| C03 | Causal chain preservation | `B1` submits bid (`ts=24`) → `SERVER` prepares broadcast (`ts=28`) → `B1` receives update (`ts=29`) | Lamport clocks satisfy `a → b ⇒ C(a) < C(b)`. | Verified in logs: `24 < 26 < 27 < 28 < 29`. | Pass |

## 3. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Bid below or equal to starting price | Submit `<= 20000` when `highestBidder` is `NONE` | Server rejects bid without updating `highestBid`. | `amount < highestBid \|\| (amount == highestBid && highestBidder.equals("NONE"))` returns `"REJECTED\|Bid must exceed current highest bid"`. | Pass |
| I02 | Bid below current highest bid | Submit a bid lower than `highestBid` | Server rejects bid and logs `"Bid Rejected"`. | `amount < highestBid` returns `"REJECTED\|Bid must exceed current highest bid"`. | Pass |
| I03 | Non-numeric or non-positive bid | Enter `"abc"` or `"-500"` in `AuctionClient` (or send invalid string to `placeBid`) | Client rejects invalid input; server also validates and returns `"REJECTED\|Invalid bid amount"`. | `AuctionClient` catches `NumberFormatException` / `bidAmount <= 0`; `AuctionServiceImpl` also logs `"Invalid Bid Format"` and rejects. | Pass |
| I04 | Bid after auction ends | Call `placeBid` when `auctionActive == false` | Server rejects the bid with `RemoteException`. | `if (!auctionActive)` throws `RemoteException("Auction has ended.")`. | Pass |
| I05 | Unregistered bidder | Call `placeBid` with unknown `bidderId` | Server rejects the bid with `RemoteException`. | `if (!bidders.containsKey(bidderId))` throws `RemoteException("Bidder not registered.")`. | Pass |
