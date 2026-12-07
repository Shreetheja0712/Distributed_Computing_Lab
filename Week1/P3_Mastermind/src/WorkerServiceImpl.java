package Week1.Mastermind.src;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;

public class WorkerServiceImpl extends UnicastRemoteObject
        implements WorkerService {

    public WorkerServiceImpl() throws RemoteException {
        super();
    }

    @Override
    public int[] evaluate(
            String secret,
            String guess,
            int start,
            int end
    ) throws RemoteException {

        // Result array
        int[] result = new int[21];

        // Evaluate assigned positions
        for (int i = start; i < end; i++) {

            int secretDigit = secret.charAt(i) - '0';
            int guessDigit = guess.charAt(i) - '0';

            // Check correct position
            if (secretDigit == guessDigit) {

                result[0]++;
            }

            // Count secret digit frequency
            result[1 + secretDigit]++;

            // Count guess digit frequency
            result[11 + guessDigit]++;
        }

        return result;
    }
}