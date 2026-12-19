import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface PrinterService extends Remote {

    void registerClient(
        String clientId,
        PrinterClientCallback callback,
        int timestamp
    ) throws RemoteException;

    Message submitPrintJob(Message request)
        throws RemoteException;

    Message completeJob(
        String clientId,
        String jobId,
        int timestamp
    ) throws RemoteException;

    Message cancelJob(
        String clientId,
        String jobId,
        int timestamp
    ) throws RemoteException;

    Message setPrinterAvailability(
        String clientId,
        String printerId,
        boolean available,
        int timestamp
    ) throws RemoteException;

    Message getQueueAndPrinters(int timestamp)
        throws RemoteException;

    void disconnectClient(
        String clientId,
        int timestamp
    ) throws RemoteException;

    List<Event> getPrintJobLog()
        throws RemoteException;
}
