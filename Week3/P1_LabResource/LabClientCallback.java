import java.rmi.Remote;
import java.rmi.RemoteException;

public interface LabClientCallback extends Remote {

    void receiveResourceUpdate(Message update)
        throws RemoteException;
}
