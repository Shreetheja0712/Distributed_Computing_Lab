# Problem 3 – Distributed Mastermind: Test Cases


## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start server | Run `java GameServer` | RMI Registry starts and the game and worker services are registered. | `GameServer.main` creates RMI registry on port `1099` and binds `"Worker1"`, `"Worker2"`, and `"GameService"`. | Pass |
| N02 | Connect player | Start the client and connect to the game service | Client successfully looks up the remote game service. | `GameClient.main` connects to `"localhost:1099"`, looks up `"GameService"`, and registers via `registerPlayer(name)`. | Pass |
| N03 | Generate secret code | Initialize a new game | Server generates and stores a four-digit secret code. | `GameServiceImpl` constructor calls `generateSecretCode()`, generating a zero-padded 4-digit `secretCode` (`String.format("%04d", random.nextInt(10000))`). | Pass |
| N04 | Submit valid guess | Submit a four-digit guess | Server accepts the guess and begins distributed evaluation. | `submitGuess` validates `guess` (`[0-9]{4}`), sets `status = "EVALUATING"`, and dispatches tasks to workers, but fails because `currentGuess` is never assigned (`currentGuess = guess` is missing), causing `NullPointerException` in workers and returning `"ERROR: Incomplete worker responses..."`. | Fail |
| N05 | Worker 1 evaluation | Server sends the assigned portion to Worker 1 | Worker 1 returns its partial evaluation result. | `WorkerServiceImpl.evaluate` logic for indices `[0, 2)` is implemented, but `evaluateWithRetry` passes `currentGuess` (`null`), throwing `NullPointerException` at `guess.charAt(i)`. | Fail |
| N06 | Worker 2 evaluation | Server sends the assigned portion to Worker 2 | Worker 2 returns its partial evaluation result. | `WorkerServiceImpl.evaluate` logic for indices `[2, 4)` is implemented, but `evaluateWithRetry` passes `currentGuess` (`null`), throwing `NullPointerException` at `guess.charAt(i)`. | Fail |
| N07 | Aggregate results | Both worker results are received | Aggregator combines the partial results and calculates final feedback. | Aggregation logic (`correctPositions`, `secretFrequency`, `guessFrequency`, `wrongPositions`) is implemented in `submitGuess`, but is unreachable because both workers fail with `NullPointerException` on `currentGuess`. | Fail |
| N08 | Correct-position feedback | Submit a guess with one or more digits in the correct positions | Feedback reports the correct-position count accurately. | Logic to sum `result1[0] + result2[0]` and return `"Correct positions: ..."` is present, but unreachable due to `currentGuess` being `null`. | Fail |
| N09 | Wrong-position feedback | Submit a guess containing secret digits in different positions | Feedback reports correct digits in wrong positions accurately. | Logic to compute `commonDigits - correctPositions` is present, but unreachable due to `currentGuess` being `null`. | Fail |
| N10 | Correct secret guess | Submit the exact secret code in a controlled test | Server reports that the code has been guessed correctly and ends the game. | Win condition (`correctPositions == 4` setting `status = "WON"` and `winner`) is implemented, but unreachable due to `currentGuess` being `null`. | Fail |

## 2. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Guess too short | Submit fewer than four digits | Server rejects the guess as invalid input. | `guess.matches("[0-9]{4}")` fails before worker dispatch; returns `"Enter exactly four digits"`. | Pass |
| I02 | Guess too long | Submit more than four digits | Server rejects the guess as invalid input. | `guess.matches("[0-9]{4}")` fails before worker dispatch; returns `"Enter exactly four digits"`. | Pass |
| I03 | Non-numeric guess | Submit letters or other non-digit characters | Server rejects the guess. | `guess.matches("[0-9]{4}")` fails before worker dispatch; returns `"Enter exactly four digits"`. | Pass |
| I04 | Submit after game ends | Submit a guess after the correct code has been found | Server rejects further guesses. | `status.equals("WON")` check runs before worker dispatch and returns `"Game has already ended"`. | Pass |
| I05 | Worker unavailable | Make a worker unavailable before submitting a guess | Server handles the worker failure according to its retry/timeout policy; it must not return fabricated feedback. | `evaluateWithRetry` retries once with `TIMEOUT = 3`s and `submitGuess` catches the exception, returning `"ERROR: Incomplete worker responses. Guess was not counted. Please retry."`. | Pass |

## 3. Distributed Worker and Failure Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| F01 | Worker response received | Submit a valid guess while both workers are available | Both workers return partial results and aggregation completes. | Fails at runtime because `currentGuess` is `null` in `GameServiceImpl`, causing `NullPointerException` in `WorkerServiceImpl.evaluate` even when both workers are available. | Fail |
| F02 | Worker response timeout | Delay or stop one worker so it does not respond within the configured timeout | Server detects the timeout and retries or rejects the evaluation according to the implementation. | `future.get(TIMEOUT, TimeUnit.SECONDS)` (`TIMEOUT = 3`) detects timeout, cancels the future, retries once in `evaluateWithRetry`, and resets `status = "READY"` on failure. | Pass |
| F03 | Worker retry | Allow a timed-out worker to respond on a retry | Server uses the successful retry result and completes aggregation. | Retry loop (`attempt < 2`) is implemented in `evaluateWithRetry`, but the retry still fails because `currentGuess` remains `null`. | Fail |
| F04 | Incomplete worker response | Make one worker fail while the other responds | Server must not treat a partial result as a complete evaluation; the guess should be retryable if that is the implemented policy. | `submitGuess` requires both `future1.get` and `future2.get` to succeed; any exception skips `guessCount++`, resets `status = "READY"`, and returns the retryable error message. | Pass |
| F05 | Duplicate or stale response | Simulate a delayed response from an earlier evaluation, if the implementation supports this test | A stale response must not be combined with a different guess. | No explicit request/guess ID is passed to `WorkerService.evaluate`; isolation relies only on `synchronized submitGuess` and `future.cancel(true)` on timeout. | Partial |

## 4. Concurrent Request Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Simultaneous guesses | Two client requests submit guesses at nearly the same time | Server serializes guess processing or otherwise associates each worker result with the correct guess; no mixed results occur. | `submitGuess` is `synchronized` on `GameServiceImpl`, serializing concurrent guess requests. | Pass |
| C02 | Parallel worker evaluation | Game server sends evaluation tasks to Worker 1 and Worker 2 concurrently | Both workers process their assigned portions independently, and the aggregator combines the matching results. | `executor.submit` dispatches `worker1` (`[0,2)`) and `worker2` (`[2,4)`) concurrently on a 4-thread pool, though worker calls currently throw `NullPointerException` due to `currentGuess == null`. | Partial |
| C03 | Concurrent worker responses | Worker 1 and Worker 2 return results at nearly the same time | Aggregator safely receives both responses and produces one consistent feedback result. | `future1.get` and `future2.get` safely await both worker futures before aggregation, though evaluation currently fails due to `currentGuess == null`. | Partial |

