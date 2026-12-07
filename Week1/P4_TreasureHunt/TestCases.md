# Problem 4 – Distributed Treasure Hunt: Test Cases

## 1. Normal Execution Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| N01 | Start server | Run `java GameServer` | RMI Registry starts and `TreasureHunt` service is bound. | `GameServer.main` creates RMI registry on port `1099` and binds `GameServiceImpl` as `"TreasureHunt"` via `registry.rebind`. | Pass |
| N02 | Register first explorer | Start a client and enter a valid name | Server creates an explorer ID and assigns a starting cell. | `registerExplorer` generates a UUID, assigns `startingPositions[0]` `(0,0)` with `resources = 100`, marks `discovered[0][0] = true`, and sets `status = "ACTIVE"`. | Pass |
| N03 | Register multiple explorers | Start additional clients within the configured limit | Each explorer receives a unique ID and an available starting position. | Up to `MAX_EXPLORERS = 3` explorers receive unique UUIDs and positions `(0,0)`, `(4,4)`, and `(0,3)` based on `explorers.size()`. | Pass |
| N04 | Display shared grid | A client requests the map | Server returns the shared grid, showing discovered cells and explorer positions. | `getGrid()` formats the `5x5` grid showing connected explorer 2-char prefixes, `grid[i][j]` for `discovered` cells, and `?` for undiscovered cells. | Pass |
| N05 | Valid movement | Explorer moves to an adjacent free cell | Server updates the explorer's position and deducts movement cost. | `moveExplorer` updates `explorer.row`/`col`, deducts `MOVE_COST = 1`, reveals `discovered[newRow][newCol] = true`, and returns `"Moved successfully"`. | Pass |
| N06 | Treasure discovery | Explorer enters a cell containing a treasure | Treasure is collected once, resources increase by the configured reward, and the global treasure count decreases. | On `'$'`, `resources += TREASURE_REWARD` (`30`), `treasuresCollected++`, `remainingTreasures--`, and `grid[newRow][newCol]` is cleared to `'.'`. | Pass |
| N07 | Trap discovery | Explorer enters a cell containing a trap | Trap penalty is applied and the trap is removed or marked as triggered according to the implementation. | On `'T'`, `resources -= TRAP_PENALTY` (`20`) and `grid[newRow][newCol]` is cleared to `'.'`; if `resources <= 0`, `connected` becomes `false`. | Pass |
| N08 | Shared discovery | One explorer discovers a cell; another requests the map/discoveries | The second explorer can see the shared discovery. | `discovered[newRow][newCol] = true` is stored in shared server state and visible to all clients via `getGrid()` and `getDiscoveries()`. | Pass |
| N09 | Explorer information | Client requests its explorer information | Server returns position, resources and collected-treasure information. | `getExplorerInfo(explorerId)` returns name, `(row,col)`, `resources`, `treasuresCollected`, and `connected` status. | Pass |
| N10 | Mission completion | Explorers collect all remaining treasures | Server changes mission status to `COMPLETED`. | When `remainingTreasures == 0`, `moveExplorer` sets `status = "COMPLETED"` and appends `"\nMISSION COMPLETED!"`. | Pass |

## 2. Invalid Operation Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| I01 | Invalid direction | Submit a direction other than UP, DOWN, LEFT or RIGHT | Server rejects the movement. | `switch (direction.toUpperCase())` default branch (and `direction == null` check) returns `"Invalid direction"`. | Pass |
| I02 | Out-of-bounds movement | Move beyond a grid boundary | Server rejects the movement and preserves the explorer's position. | `newRow < 0 \|\| newRow >= SIZE \|\| newCol < 0 \|\| newCol >= SIZE` (`SIZE = 5`) returns `"Cannot move outside the grid"` without updating position. | Pass |
| I03 | Obstacle collision | Attempt to enter a cell containing an obstacle | Server rejects the movement. | `grid[newRow][newCol] == '#'` returns `"Obstacle encountered"`. | Pass |
| I04 | Occupied cell | Attempt to enter a cell occupied by another connected explorer | Server rejects the movement. | Loop over `explorers.values()` detects `other.connected` at `(newRow, newCol)` and returns `"Cell already occupied by another explorer"`. | Pass |
| I05 | Invalid explorer ID | Submit a movement using an unknown ID | Server rejects the request. | `explorers.get(explorerId) == null` returns `"Invalid explorer"`. | Pass |
| I06 | Insufficient resources | Attempt to move when resources are below the movement cost | Server rejects the movement. | `explorer.resources < MOVE_COST` (`1`) returns `"Insufficient resources"`. | Pass |
| I07 | Explorer limit exceeded | Attempt to register beyond the configured maximum | Server rejects the additional explorer. | `explorers.size() >= MAX_EXPLORERS` (`3`) returns `"Maximum explorers reached"`. | Pass |
| I08 | Move while disconnected | Submit a move using an explorer marked disconnected | Server rejects the movement. | `!explorer.connected` check returns `"Explorer is disconnected"`. | Pass |

## 3. Disconnection and Recovery Test Cases

| Test ID | Test scenario | Input / action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| D01 | Graceful disconnection | Explorer selects Exit | Server marks the explorer disconnected and makes its cell available. | `GameClient` option `5` calls `disconnectExplorer(explorerId)`, setting `e.connected = false` (releasing cell occupancy) and calling `checkMissionFailure()`. | Pass |
| D02 | Unexpected client termination | Close a client without selecting Exit | Server detects missed heartbeats after the configured timeout and marks the explorer disconnected. | `scheduler.scheduleAtFixedRate(this::checkDisconnections, 5, 5, TimeUnit.SECONDS)` sets `e.connected = false` when `currentTime - e.lastHeartbeat > DISCONNECT_TIMEOUT` (`15000` ms). | Pass |
| D03 | Heartbeat reception | Keep a client running | Client periodically sends heartbeat requests and server refreshes its last-heartbeat time. | `GameClient` schedules `service.heartbeat(explorerId)` every `5` seconds; `GameServiceImpl.heartbeat` updates `e.lastHeartbeat = System.currentTimeMillis()`. | Pass |
| D04 | Reconnection | A disconnected explorer invokes the reconnect operation while the mission is active and its previous cell is free | Server reconnects the explorer, if supported by the implementation. | `reconnectExplorer` sets `e.connected = true` and refreshes `lastHeartbeat` if `status` is `"ACTIVE"` and the cell is free (if all explorers disconnected, `checkMissionFailure` sets `status = "FAILED"` and reconnection returns `"Mission has ended"`). | Pass |
| D05 | Reconnection to occupied cell | Attempt to reconnect when another connected explorer occupies the previous cell | Server rejects reconnection. | `reconnectExplorer` detects `other.connected` at `(e.row, e.col)` and returns `"Previous position is occupied. Cannot reconnect."`. | Pass |

## 4. Concurrent Request Test Cases

| Test ID | Test scenario | Concurrent action | Expected result | Actual result | Status |
|---|---|---|---|---|---|
| C01 | Same-cell movement conflict | Two explorers attempt to move into the same currently empty cell at nearly the same time | Server processes movement atomically; at most one explorer occupies the destination cell. | `moveExplorer` is `synchronized` on `GameServiceImpl`, so the first explorer moves in and the second fails the occupancy check (`"Cell already occupied by another explorer"`). | Pass |
| C02 | Different-cell simultaneous movement | Two explorers move to different available cells at nearly the same time | Both valid moves are processed and the shared grid remains consistent. | Synchronized `moveExplorer` serializes both updates cleanly against shared `grid` and `discovered` arrays. | Pass |
| C03 | Concurrent treasure collection | Two explorers attempt to enter the same treasure cell at nearly the same time | Only one explorer can enter and collect the treasure; reward is applied once. | Synchronized `moveExplorer` ensures the first explorer collects `'$'`, clears `grid[newRow][newCol] = '.'`, and occupies the cell before the second request is checked. | Pass |
| C04 | Concurrent map and movement requests | One client requests the map while another explorer moves | Server returns a consistent map state. | Both `getGrid()` and `moveExplorer()` are `synchronized`, preventing partial/inconsistent grid reads during a move. | Pass |
