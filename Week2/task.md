# Distributed Computing Laboratory

## Assignment 2: Java RMI and Lamport Logical Clocks

For each problem, develop a distributed application using Java RMI. The application must involve multiple clients/nodes interacting through remote method invocations.

The application must demonstrate the use of Lamport Logical Clocks to maintain the logical ordering of events in a distributed environment.

---

### Problem 1: Distributed Quiz Competition – Event Ordering and Logical Clocks

Develop a distributed quiz competition system using Java RMI. Multiple participants connect to a central quiz server and participate in a common quiz.

Each participant operates through an independent client. The server distributes questions, receives answers and maintains the scores.

The application must:
- Assign Lamport logical timestamps to important events, including:
  - Question distribution
  - Answer submission
  - Answer reception
  - Score updates
- Support multiple simultaneous answer submissions and maintain a consistent event log using logical timestamps.
- Identify concurrent answer-submission events and establish a deterministic ordering for displaying the results.

---

### Problem 2: Distributed Online Auction – Concurrent Bidding System

Develop a distributed online auction application using Java RMI. Multiple bidders participate in an auction for a common item through independent clients.

Each bidder can submit bids while the auction is active. The auction server maintains the current highest bid and broadcasts bid updates to all connected bidders.

The application must:
- Assign logical timestamps to:
  - Bid submission
  - Bid reception
  - Bid validation
  - Highest-bid updates
- Handle simultaneous bids, reject invalid bids, maintain a consistent auction history and identify the ordering of bid-related events.
- Implement a deterministic tie-breaking mechanism if two bids are concurrent or have the same amount.
- Support auction termination and winner identification.

---

## Submission Requirements

Each group must submit:
1. Problem description and identification of distributed processes.
2. Distributed system architecture diagram.
3. Event identification and event ordering table.
4. Lamport logical clock implementation.
5. Java RMI interface design.
6. Complete Java source code.
7. Test cases demonstrating normal execution, concurrent events and invalid operations.
8. Execution screenshots showing logical timestamps at different processes.
9. A comparison of causal and concurrent events with suitable examples.

---

## Additional Requirements

- Each client/process must maintain its own logical clock.
- Logical clocks must be updated for internal events, message sending and message receiving.
- Every exchanged message must carry the sender's logical timestamp.
- The receiving process must update its logical clock according to the Lamport clock rules.
- Students must demonstrate at least one example of causally related events and one example of concurrent events.
- Students must not use physical system time or `System.currentTimeMillis()` as a replacement for logical timestamps.
- The application must maintain an event log showing the process ID, event description and logical timestamp.

> **Evaluation emphasis:** The primary focus is on understanding distributed events, Lamport logical clocks, causality, concurrency and message ordering. Merely implementing the application functionality without demonstrating logical clock behaviour will not be considered a complete solution.
