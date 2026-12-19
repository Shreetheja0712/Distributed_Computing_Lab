import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface LibraryService extends Remote {

    void registerBranch(
        String branchId,
        LibraryClientCallback callback,
        int timestamp
    ) throws RemoteException;

    Message searchBooks(
        String query,
        int timestamp
    ) throws RemoteException;

    Message reserveBook(Message request)
        throws RemoteException;

    Message issueBook(
        String branchId,
        String bookId,
        String userId,
        int timestamp
    ) throws RemoteException;

    Message returnBook(
        String branchId,
        String bookId,
        String userId,
        int timestamp
    ) throws RemoteException;

    Message cancelReservation(
        String branchId,
        String bookId,
        String userId,
        int timestamp
    ) throws RemoteException;

    List<Event> getReservationHistory()
        throws RemoteException;
}
