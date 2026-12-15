# Problem 1: Distributed Quiz Competition – Event Ordering and Logical Clocks

## 1. Problem Description & Distributed Processes

This application implements a distributed quiz competition using **Java RMI** and **Lamport Logical Clocks**. Multiple participants connect through independent client processes to a central quiz server, receive a quiz question, submit answers concurrently, and observe causally and deterministically ordered events.

### Identified Distributed Processes
| Process ID | Role | Responsibilities |
|---|---|---|
| `SERVER` (`QuizServer` / `QuizServiceImpl`) | Central Coordinator | Hosts the RMI Registry (`1099`), manages participant registration, distributes questions, validates answers, updates scores, detects concurrent submissions, broadcasts score updates, and maintains the ordered server event log. |
| `P1`, `P2`, ... (`QuizClient` + `ClientCallback`) | Participant Nodes | Maintain independent `LamportClock` instances, register callbacks, request questions, submit answers with logical timestamps, receive asynchronous score broadcasts, and log local events. |

---

## 2. Distributed System Architecture Diagram

```mermaid
flowchart LR
    RMI["RMI Registry (localhost:1099)\nBound: QuizService"]
    S["QuizServer / QuizServiceImpl\n(Process: SERVER)\nLamportClock + EventLog"]
    C1["QuizClient (P1)\nLamportClock(P1)\nClientCallback"]
    C2["QuizClient (P2)\nLamportClock(P2)\nClientCallback"]

    S -- "rebind(QuizService)" --> RMI
    C1 -- "lookup(QuizService)" --> RMI
    C2 -- "lookup(QuizService)" --> RMI

    C1 -- "joinQuiz / getQuestion / submitAnswer\n(Message + ts)" --> S
    C2 -- "joinQuiz / getQuestion / submitAnswer\n(Message + ts)" --> S

    S -- "receiveScoreUpdate(Message + ts)" --> C1
    S -- "receiveScoreUpdate(Message + ts)" --> C2
```

---

## 3. Java RMI Interface Design

### `QuizService` (Server Remote Interface)
- `void joinQuiz(String participantId, QuizClientCallback callback, int timestamp)` — Registers a participant and its callback; updates server clock via `receiveEvent(timestamp)`.
- `Message getQuestion(String participantId, int timestamp)` — Returns the quiz question wrapped in a `Message` with the server's send timestamp.
- `void submitAnswer(Message answer)` — Receives a participant's answer `Message`, detects concurrent submissions, validates the answer, updates score, and broadcasts updates.
- `int getScore(String participantId)` — Returns the current score for the given participant.
- `List<Event> getEventLog()` — Returns the server event log sorted deterministically by `(timestamp, processId, description)`.

### `QuizClientCallback` (Client Remote Callback Interface)
- `void receiveQuestion(Message question)` — Receives pushed question messages and updates the client's Lamport clock.
- `void receiveScoreUpdate(Message update)` — Receives score broadcast notifications and updates the client's Lamport clock.

---

## 4. Event Identification & Event Ordering Table (Observed Run)

| Logical Timestamp | Process ID | Event Type | Event Description |
|---|---|---|---|
| `1` | `SERVER` | Internal | `Quiz Initialized` |
| `1` | `P1` / `P2` | Internal | `Client Initialized` |
| `2` | `P1` / `P2` | Send | `Registration Request Sent` |
| `4` | `SERVER` | Internal (post-receive) | `Participant Joined: P2` |
| `6` | `SERVER` | Internal (post-receive) | `Participant Joined: P1` |
| `8` | `SERVER` | Send | `Question Distributed to P2` |
| `9` | `P2` | Receive | `Question Received` (received `ts=8`) |
| `10` | `SERVER` | Send | `Question Distributed to P1` |
| `10` | `P2` | Send | `Answer Submitted` (`Python`) |
| `11` | `P1` | Receive | `Question Received` (received `ts=10`) |
| `12` | `P1` | Send | `Answer Submitted` (`Java`) |
| `12` | `SERVER` | Internal (post-receive) | `Answer Validated: P2` |
| `13` | `SERVER` | Internal | `Score Updated: P2 = 0` |
| `14` | `SERVER` | Send | `Score Update Sent to P1` |
| `15` | `SERVER` | Send | `Score Update Sent to P2` |
| `15` | `P1` | Receive | `Score Update Received` (received `ts=14`) |
| `16` | `P2` | Receive | `Score Update Received` (received `ts=15`) |
| `16` | `SERVER` | Receive / Detection | `Concurrent Answer Detected: P1 (ts=12) with P2 (ts=10)` |
| `17` | `SERVER` | Internal | `Answer Validated: P1` |
| `18` | `SERVER` | Internal | `Score Updated: P1 = 10` |
| `19` | `SERVER` | Send | `Score Update Sent to P1` |
| `20` | `SERVER` | Send | `Score Update Sent to P2` |
| `20` | `P1` | Receive | `Score Update Received` (received `ts=19`) |
| `21` | `P2` | Receive | `Score Update Received` (received `ts=20`) |

---

## 5. Causal vs. Concurrent Events Comparison

| Property | Causally Related Events (`a → b`) | Concurrent Events (`a ∥ b`) |
|---|---|---|
| **Definition** | Event `a` can causally influence event `b` (same process order or send → receive chain). | Neither event can causally influence the other (`!(a → b)` and `!(b → a)`). |
| **Lamport Clock Condition** | `a → b ⇒ C(a) < C(b)` always holds. | `C(a)` and `C(b)` may be equal or ordered arbitrarily without implying causality. |
| **Example from Observed Run** | `SERVER: Question Distributed to P1 (ts=10)` → `P1: Question Received (ts=11)` → `P1: Answer Submitted (ts=12)` → `SERVER: Answer Validated: P1 (ts=17)`. | `P2: Answer Submitted (ts=10)` and `P1: Answer Submitted (ts=12)` — both clients submitted their answers independently after receiving the question, before receiving any score broadcast from the other's submission. |
| **Handling in Application** | Client and server clocks advance monotonically via `max(local, msgTs) + 1`. | Server logs `Concurrent Answer Detected: P1 (ts=12) with P2 (ts=10)` and `getEventLog()` establishes a deterministic total order via `(timestamp, processId, description)`. |
