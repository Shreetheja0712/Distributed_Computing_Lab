
import java.rmi.Remote;
import java.rmi.RemoteException;

public interface AuctionClientCallback extends Remote {

    void receiveBidUpdate(Message update)
        throws RemoteException;

    void receiveAuctionResult(Message result)
        throws RemoteException;
}
