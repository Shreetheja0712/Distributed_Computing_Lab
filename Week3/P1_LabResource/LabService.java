import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface LabService extends Remote {

    void registerStudent(
        String studentId,
        LabClientCallback callback,
        int timestamp
    ) throws RemoteException;

    Message getResources(int timestamp)
        throws RemoteException;

    Message requestResource(Message request)
        throws RemoteException;

    Message releaseResource(
        String studentId,
        String resourceId,
        int timestamp
    ) throws RemoteException;

    void disconnectStudent(
        String studentId,
        int timestamp
    ) throws RemoteException;

    List<Event> getAllocationLog()
        throws RemoteException;
}
