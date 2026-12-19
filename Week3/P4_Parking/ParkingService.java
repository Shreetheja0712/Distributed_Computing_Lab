import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface ParkingService extends Remote {

    void registerEntryPoint(
        String gateId,
        ParkingClientCallback callback,
        int timestamp
    ) throws RemoteException;

    Message getParkingStatus(int timestamp)
        throws RemoteException;

    Message requestParking(Message request)
        throws RemoteException;

    Message exitParking(
        String gateId,
        String vehicleId,
        int timestamp
    ) throws RemoteException;

    void disconnectEntryPoint(
        String gateId,
        int timestamp
    ) throws RemoteException;

    List<Event> getEventLog()
        throws RemoteException;
}
