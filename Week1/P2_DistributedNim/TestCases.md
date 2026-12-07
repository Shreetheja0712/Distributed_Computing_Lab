# Problem 2 – Distributed Nim: Test Cases


## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start server | Run `java GameServer` | RMI Registry starts and the Nim service is bound. | Main class is `NimServer` (not `GameServer`); `NimServer.main` creates RMI registry on port `1099` and binds `NimServiceImpl` as `"NimService"`. | Pass |
| N02 | Register players | Two or more players register | Server assigns each player a unique ID and adds them to the game. | `NimServiceImpl.registerPlayer` generates a UUID, stores ID/name, sets `active[idx] = true`, and increments `playerCount` (up to `MAX_PLAYERS = 4`). | Pass |
| N03 | Start game | A player issues the start command after the minimum number of players have joined | Game enters `IN_PROGRESS` and selects the first active player. | `startGame` verifies `playerCount >= 2` and `status` is `"WAITING"`, sets `status = "IN_PROGRESS"`, `currentPlayerIndex = 0`, and calls `startTurnTimer()`. | Pass |
| N04 | Display piles | A client requests or displays the game state | Current object counts in all piles are displayed. | `getPiles()` returns `piles.clone()` (initialized to `{3, 4, 5}`), and `NimClient` prints `Pile 1` through `Pile 3` object counts. | Pass |
| N05 | Valid removal | Current player selects a non-empty pile and removes a permitted positive number of objects | Selected pile is reduced by the requested number of objects. | `makeMove` validates turn, pile bounds, and `1 <= count <= piles[pileIndex]`, then executes `piles[pileIndex] -= count`. | Pass |
| N06 | Turn rotation | A valid non-winning move is made | Turn passes to the next active player. | `moveToNextPlayer()` advances `currentPlayerIndex = (currentPlayerIndex + 1) % playerCount` to the next `active` player and calls `startTurnTimer()`. | Pass |
| N07 | Winning move | Current player removes the final object | Game declares that player the winner and enters `FINISHED`. | `allPilesEmpty()` returns `true`, setting `winner = playerNames[playerIndex]`, `status = "FINISHED"`, incrementing `turnVersion`, and returning `"Congratulations! You won!"`. | Pass |
| N08 | Multiplayer game | Three or four players register and take turns | Server maintains one shared game state and rotates turns among active players. | `NimServiceImpl` supports `MAX_PLAYERS = 4` in shared arrays (`playerIds`, `playerNames`, `active`) and rotates turns via `moveToNextPlayer()`. | Pass |

## 2. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Invalid pile index | Select a pile index outside the available range | Server rejects the move; piles remain unchanged. | `pileIndex < 0 || pileIndex >= piles.length` returns `"Invalid pile"` without modifying `piles`. | Pass |
| I02 | Empty pile | Attempt to remove objects from a pile containing zero objects | Server rejects the move. | For `count > 0` on a 0-object pile, `count > piles[pileIndex]` triggers and returns `"Not enough objects in this pile"`. | Pass |
| I03 | Zero objects | Request removal of zero objects | Server rejects the move. | `count <= 0` check returns `"You must remove at least one object"`. | Pass |
| I04 | More objects than available | Request removal of more objects than the selected pile contains | Server rejects the move. | `count > piles[pileIndex]` check returns `"Not enough objects in this pile"`. | Pass |
| I05 | Out-of-turn move | A player other than the current player submits a move | Server rejects the request and preserves the current turn. | `playerIndex != currentPlayerIndex` returns `"Not your turn"` and leaves `currentPlayerIndex` unchanged. | Pass |
| I06 | Player limit exceeded | Attempt to register a player beyond the configured maximum | Server rejects the additional registration. | `playerCount >= MAX_PLAYERS` (4) returns `"ERROR: Maximum players reached"`. | Pass |
| I07 | Registration after game starts | Attempt to register another player after the game has entered `IN_PROGRESS` | Server rejects late registration. | `status.equals("IN_PROGRESS") || status.equals("FINISHED")` returns `"ERROR: Game has already started"`. | Pass |

## 3. Timeout and Failure-Handling Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| T01 | Player timeout | Current player makes no move before the configured timeout | Server detects the timeout and applies the configured timeout policy. | `scheduler.schedule` runs `handleTimeout(currentVersion)` after `TURN_TIMEOUT = 30` seconds and sets `active[timedOutPlayer] = false`. | Pass |
| T02 | Next-player selection after timeout | A player times out and is removed from active play | Server selects the next active player. | When `activeCount > 1`, `handleTimeout` calls `moveToNextPlayer()` and `startTurnTimer()`. | Pass |
| T03 | Only one active player remains | Timeouts leave one active player | Server declares the remaining player the winner, if this is the policy implemented. | When `activeCount <= 1`, `handleTimeout` sets `status = "FINISHED"`, assigns `winner = playerNames[lastActivePlayer]` (for `activeCount == 1`), and increments `turnVersion`. | Pass |
| T04 | Stale timeout task | A player makes a valid move just before an old timeout task fires | An obsolete timeout task must not eliminate the wrong player or affect a later turn. | `startTurnTimer()` increments `turnVersion`; `handleTimeout(version)` checks `version != turnVersion` and returns immediately for stale tasks. | Pass |

## 4. Concurrent Request Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Simultaneous move requests | Two clients submit moves at nearly the same time | Server serializes state-changing operations; only the current player's valid move is accepted. | `makeMove` is `synchronized`, serializing concurrent requests; only the current player's move is accepted and the other receives `"Not your turn"` (or `"Game is not in progress"`). | Pass |
| C02 | Same-pile concurrent requests | Two clients attempt to remove objects from the same pile at nearly the same time | Server prevents inconsistent pile updates; invalid or out-of-turn request is rejected. | Synchronized `makeMove` ensures atomic pile validation and update; any out-of-turn or over-limit second request is rejected. | Pass |
| C03 | Move and timeout overlap | A move request arrives near the turn timeout | Server applies one consistent outcome; the move and timeout must not both advance or corrupt the turn. | Both `makeMove` and `handleTimeout` are `synchronized`; if `makeMove` runs first, `turnVersion` increments so `handleTimeout` exits; if `handleTimeout` runs first, `active[timedOutPlayer]` becomes `false` so `makeMove` returns `"You are no longer active in this game"`. | Pass |


