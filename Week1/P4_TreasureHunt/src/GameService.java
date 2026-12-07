package Week1.TreasureHunt.src;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface GameService extends Remote {

    // Register a new explorer
    String registerExplorer(String name) throws RemoteException;

    // Move explorer
    String moveExplorer(
            String explorerId,
            String direction
    ) throws RemoteException;

    // Get current grid
    String getGrid() throws RemoteException;

    // Get explorer information
    String getExplorerInfo(String explorerId)
            throws RemoteException;

    // Get shared discoveries
    String getDiscoveries() throws RemoteException;

    // Send heartbeat
    void heartbeat(String explorerId) throws RemoteException;

    // Reconnect a disconnected explorer
    String reconnectExplorer(String explorerId)
            throws RemoteException;

    // Disconnect explorer
    void disconnectExplorer(String explorerId)
            throws RemoteException;

    // Get mission status
    String getStatus() throws RemoteException;

    // Get remaining treasures
    int getRemainingTreasures() throws RemoteException;
}
