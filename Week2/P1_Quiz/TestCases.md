# Problem 1 – Distributed Quiz Competition: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start quiz server | Run `java QuizServer` | RMI Registry starts on port `1099` and `QuizService` is bound. | `QuizServer` started RMI Registry on port `1099`, initialized `SERVER` Lamport clock (`1`), and bound `QuizService`. | Pass |
| N02 | Register participants | Start `QuizClient` for `P1` and `P2` and enter IDs | Clients initialize independent Lamport clocks and register callbacks via `joinQuiz`. | `P2` and `P1` sent registration requests (`ts=2`) and were registered on `SERVER` (`ts=4`, `ts=6`). | Pass |
| N03 | Distribute question | Clients call `getQuestion(participantId, ts)` | Server updates clock, ticks send event, and returns `Message` with timestamp. | `SERVER` sent question to `P2` (`ts=8`) and `P1` (`ts=10`); clients updated clocks on receipt (`P2: 9`, `P1: 11`). | Pass |
| N04 | Submit valid answer | `P1` submits `"Java"` (`ts=12`) and `P2` submits `"Python"` (`ts=10`) | Server validates answers, updates scores (`+10` for `"Java"`, `0` for `"Python"`), and logs events. | `P2` scored `0` (`SERVER ts=13`) and `P1` scored `10` (`SERVER ts=18`). | Pass |
| N05 | Broadcast score updates | Server calls `receiveScoreUpdate` on connected callbacks | All connected clients receive score notifications and update their Lamport clocks. | `P1` received updates at `ts=15` and `ts=20`; `P2` received updates at `ts=16` and `ts=21`. | Pass |
| N06 | Retrieve ordered event log | Client selects option `2` (`getEventLog()`) | Server returns events sorted deterministically by `(timestamp, processId, description)`. | `P1` retrieved and displayed all 17 server events in strictly increasing timestamp order (`1` to `23`). | Pass |

## 2. Concurrent Event Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Simultaneous answer submissions | `P1` (`ts=12`) and `P2` (`ts=10`) submit answers before receiving each other's score broadcast | Server serializes processing and detects/logs the concurrent submission. | `SERVER` logged `Concurrent Answer Detected: P1 (ts=12) with P2 (ts=10)` at `SERVER ts=16`. | Pass |
| C02 | Deterministic result ordering | Multiple events occur across `SERVER`, `P1`, and `P2` | `getEventLog()` produces a consistent total order using `(timestamp, processId, description)`. | `QuizServiceImpl.getEventLog()` sorted all events deterministically without ambiguity. | Pass |
| C03 | Causal chain preservation | `SERVER` sends question (`ts=10`) → `P1` receives (`ts=11`) → `P1` submits answer (`ts=12`) → `SERVER` receives (`ts=16`) | Lamport clocks satisfy `a → b ⇒ C(a) < C(b)` across all causal hops. | Verified in logs: `10 < 11 < 12 < 16`. | Pass |

## 3. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Empty participant ID | Enter blank ID in `QuizClient` | Client rejects empty ID before contacting server. | `QuizClient` checks `participantId.isEmpty()` and exits with `"Participant ID cannot be empty."`. | Pass |
| I02 | Unregistered participant | Call `getQuestion` or `submitAnswer` with unknown ID | Server rejects request with `RemoteException`. | `QuizServiceImpl` checks `participants.containsKey(participantId)` and throws `"Participant not registered"` / `"Unknown participant"`. | Pass |
| I03 | Duplicate answer submission | Same participant calls `submitAnswer` twice | Server rejects duplicate submission and logs event. | `answeredParticipants.contains(participantId)` logs `"Duplicate Answer Rejected"` and throws `RemoteException("Answer already submitted")`. | Pass |
| I04 | Invalid answer format | Submit `Message` content without `"1|"` prefix | Server rejects malformed payload and logs event. | `parts.length != 2 \|\| !parts[0].equals("1")` logs `"Invalid Answer Format"` and throws `RemoteException("Invalid answer format")`. | Pass |
