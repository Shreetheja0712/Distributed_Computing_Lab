import java.rmi.*;

public interface GameService extends Remote {
    String registerPlayer(String playerName) throws RemoteException;

    char getcurrentPlayer() throws RemoteException;

    String getPlayerName(String playerId) throws RemoteException;

    char getPlayerSymbol(String playerId) throws RemoteException;

    char[][] getBoard() throws RemoteException;

    String getStatus() throws RemoteException;

    String makeMove(String playerId, int row, int col) throws RemoteException;
}