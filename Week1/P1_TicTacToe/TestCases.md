# Problem 1 – Distributed Tic-Tac-Toe: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start server | Run `java GameServer` | RMI Registry starts and `GameService` is bound successfully. | `GameServer.main` creates RMI registry on port `1099` (`LocateRegistry.createRegistry(1099)`) and binds `GameServiceImpl` as `"GameService"` via `registry.rebind`. | Pass |
| N02 | Register Player X | Start first client and enter a player name | Server registers the player and returns a player ID. | `GameServiceImpl.registerPlayer` generates a UUID for `player1Id`, stores `player1Name`, assigns `'X'`, and returns `player1Id` while `status` is `"WAITING"`. | Pass |
| N03 | Register Player O | Start second client and enter a player name | Server registers the second player. | Second `registerPlayer` call generates a UUID for `player2Id`, stores `player2Name`, assigns `'O'`, and returns `player2Id`. | Pass |
| N04 | Start game | Both players are registered | Game enters `IN_PROGRESS` and assigns the first turn. | On registering `player2Id`, `status` transitions to `"IN_PROGRESS"` and `currentPlayer` is initialized to `'X'`. | Pass |
| N05 | Make a valid move | Current player selects an empty cell | Move is accepted and the shared board is updated. | `makeMove` validates turn, bounds (`0–2`), and `board[row][col] == ' '`, writes `symbol` to `board[row][col]`, and returns `"Move accepted. Next player's turn."`. | Pass |
| N06 | Switch turns | Player X makes a valid move | Current turn changes to Player O, or vice versa. | After a non-terminal valid move, `currentPlayer` toggles via `(currentPlayer == 'X') ? 'O' : 'X'`. | Pass |
| N07 | Retrieve board | A client requests the board | Server returns the current shared board. | Synchronized `getBoard()` returns the `3x3` `char[][]` `board` array to `GameClient`. | Pass |
| N08 | Win detection | A player completes a row, column or diagonal | Server declares the corresponding player as winner. | `checkWin(symbol)` checks all 3 rows, 3 columns, and 2 diagonals; sets `status` to `"X_WON"` or `"O_WON"` and returns `"Player " + playerName + " wins!"`. | Pass |
| N09 | Draw detection | Fill all nine cells without a winning combination | Server declares a draw. | `isBoardFull()` detects no `' '` cells remain after `checkWin` is false; sets `status = "DRAW"` and returns `"It's a draw!"`. | Pass |

## 2. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Move to occupied cell | Select a cell already containing X or O | Server rejects the move; board remains unchanged. | `board[row][col] == ' '` check fails and `makeMove` returns `"INVALID_MOVE"` without modifying `board`. | Pass |
| I02 | Out-of-range row | Submit a row outside the valid range 0–2 | Server rejects the move. | `row >= 0 && row < 3` check fails and `makeMove` returns `"INVALID_MOVE"`. | Pass |
| I03 | Out-of-range column | Submit a column outside the valid range 0–2 | Server rejects the move. | `col >= 0 && col < 3` check fails and `makeMove` returns `"INVALID_MOVE"`. | Pass |
| I04 | Wrong player's turn | Player O attempts a move when it is X's turn | Server rejects the request and preserves the turn. | `symbol == getcurrentPlayer()` check fails; returns `"It's not your turn."` and leaves `currentPlayer` unchanged. | Pass |
| I05 | Invalid player ID | Submit a move using an unknown player ID | Server rejects the request. | Unknown non-null `playerId` fails `player1Id`/`player2Id` checks and returns `"Invalid player ID."` (note: a `null` `playerId` would throw `NullPointerException`). | Pass |
| I06 | Move after game ends | Submit a move after a win or draw | Server rejects the move because the game is no longer active. | `status.equals("IN_PROGRESS")` check fails for `"X_WON"`, `"O_WON"`, or `"DRAW"`, returning `"Game is not in progress."`. | Pass |

## 3. Concurrent Request Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Simultaneous moves to different cells | Both clients submit move requests at nearly the same time | Server processes requests serially; only a move valid for the current turn is accepted. | `makeMove` is `synchronized` on `GameServiceImpl`, serializing calls; only the request matching `currentPlayer` succeeds, while the other receives `"It's not your turn."`. | Pass |
| C02 | Same-cell conflict | Both clients attempt to select the same empty cell at nearly the same time | At most one request can occupy the cell; the other request is rejected if it is otherwise processed as a valid request. | Synchronized `makeMove` ensures the first valid caller writes `board[row][col]` and advances `currentPlayer` (or ends the game), causing the second caller to be rejected. | Pass |
| C03 | Concurrent board reads | Both clients request the board while a move is being made | Each response represents a consistent server-side board state. | Both `getBoard()` and `makeMove()` are `synchronized`, preventing reads from observing a partially updated `board`. | Pass |


