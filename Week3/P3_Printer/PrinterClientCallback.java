import java.rmi.Remote;
import java.rmi.RemoteException;

public interface PrinterClientCallback extends Remote {

    void receiveJobUpdate(Message update)
        throws RemoteException;
}
