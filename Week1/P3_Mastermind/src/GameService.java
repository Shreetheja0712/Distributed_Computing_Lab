package Week1.Mastermind.src;
import java.rmi.Remote;
import java.rmi.RemoteException;

public interface GameService extends Remote {

    // Register a player
    String registerPlayer(String name) throws RemoteException;

    // Submit a four-digit guess
    String submitGuess(String playerId, String guess)
            throws RemoteException;

    // Get game status
    String getStatus() throws RemoteException;

    // Get number of guesses
    int getGuessCount() throws RemoteException;

    // Get winner
    String getWinner() throws RemoteException;
}