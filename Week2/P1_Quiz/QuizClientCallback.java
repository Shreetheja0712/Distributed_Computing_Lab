
import java.rmi.Remote;
import java.rmi.RemoteException;

public interface QuizClientCallback extends Remote {

    // Receive a question from server
    void receiveQuestion(
        Message question
    ) throws RemoteException;

    // Receive score update
    void receiveScoreUpdate(
        Message update
    ) throws RemoteException;
}
