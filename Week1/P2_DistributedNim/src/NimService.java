import java.rmi.Remote;
import java.rmi.RemoteException;

public interface NimService extends Remote {

    // Register a player
    String registerPlayer(String name) throws RemoteException;

    // Start the game
    String startGame(String playerId) throws RemoteException;

    // Get player information
    String getPlayer(String playerId) throws RemoteException;

    // Get current piles
    int[] getPiles() throws RemoteException;

    // Get game status
    String getStatus() throws RemoteException;

    // Get current player's name
    String getCurrentPlayer() throws RemoteException;

    // Make a move
    String makeMove(
            String playerId,
            int pileIndex,
            int count
    ) throws RemoteException;

    // Get remaining turn time
    int getTimeRemaining() throws RemoteException;

    // Get winner
    String getWinner() throws RemoteException;

    // Get registered player count
    int getPlayerCount() throws RemoteException;
}