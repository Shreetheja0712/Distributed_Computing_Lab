# Problem 2: Distributed Online Auction – Concurrent Bidding System

## 1. Problem Description & Distributed Processes

This application implements a distributed online auction using **Java RMI** and **Lamport Logical Clocks**. Multiple bidders participate concurrently in an auction for a common item (`Laptop`, starting price `Rs. 20000`), submitting bids, receiving live highest-bid broadcasts, resolving concurrent/equal bids deterministically, and terminating the auction with winner declaration.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `AUCTION_SERVER` (`AuctionServer` / `AuctionServiceImpl`) | Central Auctioneer | Hosts the RMI Registry (`1099`), manages bidder registration, validates bids, evaluates deterministic tie-breaking, broadcasts live bid updates and final results, and maintains the ordered auction event log. |
| `B1`, `B2`, ... (`AuctionClient` + `ClientCallback`) | Bidder Nodes | Maintain independent `LamportClock` instances, place bids with logical timestamps, query auction status, receive live bid updates and auction results via callbacks, and log local events. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: AuctionService"]
    S["AuctionServer / AuctionServiceImpl\n(Process: AUCTION_SERVER)\nLamportClock + Tie-Breaker + EventLog"]
    B1["AuctionClient (B1)\nLamportClock(B1)\nClientCallback"]
    B2["AuctionClient (B2)\nLamportClock(B2)\nClientCallback"]

    S -- "rebind(AuctionService)" --> RMI
    B1 -- "lookup(AuctionService)" --> RMI
    B2 -- "lookup(AuctionService)" --> RMI

    B1 -- "joinAuction / placeBid / getAuctionStatus / endAuction\n(Message + ts)" --> S
    B2 -- "joinAuction / placeBid / getAuctionStatus / endAuction\n(Message + ts)" --> S

    S -- "receiveBidUpdate / receiveAuctionResult\n(Message + ts)" --> B1
    S -- "receiveBidUpdate / receiveAuctionResult\n(Message + ts)" --> B2
```

---

## 3. Java RMI Interface Design

### `AuctionService` (Server Remote Interface)
- `void joinAuction(String bidderId, AuctionClientCallback callback, int timestamp)` — Registers a bidder and its callback; updates server clock.
- `Message placeBid(Message bid)` — Validates bid amount, applies deterministic tie-breaking on equal-amount bids, broadcasts `receiveBidUpdate` to all bidders, and returns an `ACCEPTED` or `REJECTED` `Message`.
- `Message getAuctionStatus(int timestamp)` — Returns `itemName|highestBid|highestBidder|auctionActive` wrapped in a `Message`.
- `Message endAuction(int timestamp)` — Terminates the auction, determines the winner, broadcasts `receiveAuctionResult` to all bidders, and returns the final result `Message`.
- `List<Event> getServerEventLog()` — Returns the server event log sorted deterministically by `(timestamp, processId)`.

### `AuctionClientCallback` (Client Remote Callback Interface)
- `void receiveBidUpdate(Message update)` — Receives live highest-bid updates and updates the bidder's Lamport clock.
- `void receiveAuctionResult(Message result)` — Receives final auction winner notification and updates the bidder's Lamport clock.

---

## 4. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `AUCTION_SERVER` | Internal | `Auction Initialized: Laptop` |
| `1` | `B1` / `B2` | Internal | `Client Initialized` |
| `2` | `B1` / `B2` | Send | `Join Request Sent` |
| `4` | `AUCTION_SERVER` | Internal (post-receive) | `Bidder Joined: B2` |
| `6` | `AUCTION_SERVER` | Internal (post-receive) | `Bidder Joined: B1` |
| `11` | `B2` | Send | `Bid Submitted: Rs. 22000` |
| `14` | `B1` | Send | `Bid Submitted: Rs. 25000` |
| `14` | `AUCTION_SERVER` | Internal (post-receive) | `Bid Received: B2 = 22000.0 (clientTs=11)` |
| `15` | `AUCTION_SERVER` | Internal | `Highest Bid Updated: B2 = 22000.0` |
| `16` | `AUCTION_SERVER` | Send | `Bid Update Broadcast Prepared` |
| `19` | `AUCTION_SERVER` | Internal (post-receive) | `Bid Received: B1 = 25000.0 (clientTs=14)` |
| `20` | `AUCTION_SERVER` | Internal | `Highest Bid Updated: B1 = 25000.0` |
| `21` | `AUCTION_SERVER` | Send | `Bid Update Broadcast Prepared` |
| `24` | `B1` | Send | `Bid Submitted: Rs. 30000` |
| `24` | `B2` | Send | `Bid Submitted: Rs. 30000` |
| `26` | `AUCTION_SERVER` | Internal (post-receive) | `Bid Received: B1 = 30000.0 (clientTs=24)` |
| `27` | `AUCTION_SERVER` | Internal | `Highest Bid Updated: B1 = 30000.0` |
| `28` | `AUCTION_SERVER` | Send | `Bid Update Broadcast Prepared` |
| `31` | `AUCTION_SERVER` | Internal (post-receive) | `Bid Received: B2 = 30000.0 (clientTs=24)` |
| `32` | `AUCTION_SERVER` | Internal | `Tie-Breaker Evaluated: B2 (ts=24) vs B1 (ts=24)` |
| `33` | `AUCTION_SERVER` | Internal | `Bid Rejected (Tie-Breaker Lost): B2` |
| `42` | `AUCTION_SERVER` | Internal (post-receive) | `Auction Ended` |
| `43` | `AUCTION_SERVER` | Internal | `Winner: B1 \| Winning Bid: 30000.0` |
| `45` | `B1` | Receive | `Auction Result Received` (received `ts=44`) |

---

## 5. Causal vs. Concurrent Events Comparison

| Property | Causally Related Events (`a → b`) | Concurrent Events (`a ∥ b`) |
|---|---|---|
| **Definition** | Event `a` causally precedes event `b` along local execution or a message send/receive chain. | Neither event causally precedes the other (`!(a → b)` and `!(b → a)`). |
| **Lamport Clock Condition** | `a → b ⇒ C(a) < C(b)` always holds. | `C(a)` and `C(b)` can be identical (`C(a) = C(b)`) or unrelated. |
| **Example from Observed Run** | `B1: Bid Submitted: Rs. 30000 (ts=24)` → `AUCTION_SERVER: Highest Bid Updated (ts=27)` → `AUCTION_SERVER: Bid Update Broadcast (ts=28)` → `B1: Bid Update Received (ts=29)`. | `B1: Bid Submitted: Rs. 30000 (ts=24)` and `B2: Bid Submitted: Rs. 30000 (ts=24)` — both bidders submitted `30000` at identical Lamport timestamp `24` without causal dependency. |
| **Handling in Application** | Clocks advance via `max(local, msgTs) + 1` on every RPC request/response/callback. | Deterministic tie-breaker compares `(clientTimestamp, bidderId)`: `B1` (`ts=24`) beats `B2` (`ts=24`) because `"B1".compareTo("B2") < 0`. |
