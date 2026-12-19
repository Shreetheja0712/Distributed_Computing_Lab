import java.rmi.Remote;
import java.rmi.RemoteException;

public interface ParkingClientCallback extends Remote {

    void receiveAvailabilityUpdate(Message update)
        throws RemoteException;
}
