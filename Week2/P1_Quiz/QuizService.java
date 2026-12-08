import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

public interface QuizService extends Remote {

    // Register a participant
    void joinQuiz(
        String participantId,
        QuizClientCallback callback,
        int timestamp
    ) throws RemoteException;

    // Request the current question
    Message getQuestion(
        String participantId,
        int timestamp
    ) throws RemoteException;

    // Submit an answer
    void submitAnswer(
        Message answer
    ) throws RemoteException;

    // Get participant score
    int getScore(
        String participantId
    ) throws RemoteException;

    // Get event log
    List<Event> getEventLog() throws RemoteException;
}
