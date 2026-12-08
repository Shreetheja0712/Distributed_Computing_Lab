
import java.rmi.Remote;
import java.rmi.RemoteException;

public interface AuctionService extends Remote {

    void joinAuction(
        String bidderId,
        AuctionClientCallback callback,
        int timestamp
    ) throws RemoteException;

    Message placeBid(Message bid)
        throws RemoteException;

    Message getAuctionStatus(int timestamp)
        throws RemoteException;

    Message endAuction(int timestamp)
        throws RemoteException;
}
