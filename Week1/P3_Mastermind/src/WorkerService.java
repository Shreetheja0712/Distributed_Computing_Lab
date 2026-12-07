package Week1.Mastermind.src;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface WorkerService extends Remote {

    int[] evaluate(
            String secret,
            String guess,
            int start,
            int end
    ) throws RemoteException;
}