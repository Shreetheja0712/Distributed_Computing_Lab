import java.rmi.Remote;
import java.rmi.RemoteException;

public interface LibraryClientCallback extends Remote {

    void receiveAvailabilityUpdate(Message update)
        throws RemoteException;
}
