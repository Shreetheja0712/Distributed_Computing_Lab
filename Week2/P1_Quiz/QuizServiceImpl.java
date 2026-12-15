
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.*;

public class QuizServiceImpl extends UnicastRemoteObject
        implements QuizService {

    private final LamportClock clock =
            new LamportClock("SERVER");

    private final Map<String, QuizClientCallback> participants =
            new HashMap<>();

    private final Map<String, Integer> scores =
            new HashMap<>();

    private final List<Event> eventLog =
            new ArrayList<>();

    private final Set<String> answeredParticipants =
            new HashSet<>();

    private final Map<String, Integer> submissionTimestamps =
            new HashMap<>();

    private final Map<String, Integer> lastBroadcastSentClock =
            new HashMap<>();

    private final String question =
            "What is the main language used in Java RMI?";

    private final String correctAnswer = "Java";

    private boolean quizActive = true;

    public QuizServiceImpl() throws RemoteException {
        super();

        clock.tick();

        logEvent("Quiz Initialized");
    }

    // Record an event using the server's logical clock
    private void logEvent(String description) {

        Event event = new Event(
                clock.getProcessId(),
                description,
                clock.getClock()
        );

        eventLog.add(event);

        System.out.println(event);
    }

    // 1. Register participant
    @Override
    public synchronized void joinQuiz(
            String participantId,
            QuizClientCallback callback,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        if (participants.containsKey(participantId)) {
            System.out.println(
                    "Participant already registered: " + participantId
            );
            return;
        }

        participants.put(participantId, callback);
        scores.put(participantId, 0);

        clock.tick();

        logEvent("Participant Joined: " + participantId);
    }

    // 2. Distribute question
    @Override
    public synchronized Message getQuestion(
            String participantId,
            int timestamp) throws RemoteException {

        clock.receiveEvent(timestamp);

        if (!participants.containsKey(participantId)) {
            throw new RemoteException("Participant not registered");
        }

        if (!quizActive) {
            throw new RemoteException("Quiz has ended");
        }

        int sendTimestamp = clock.sendEvent();

        logEvent("Question Distributed to " + participantId);

        String content = "1|" + question;

        return new Message(
                "SERVER",
                content,
                sendTimestamp
        );
    }

    // 3. Receive and validate answer
    @Override
    public synchronized void submitAnswer(
            Message answer) throws RemoteException {

        String participantId = answer.getSenderId();

        // Update server clock after receiving the answer
        clock.receiveEvent(answer.getTimestamp());

        if (!participants.containsKey(participantId)) {
            throw new RemoteException("Unknown participant");
        }

        if (!quizActive) {
            throw new RemoteException("Quiz has ended");
        }

        // Reject duplicate submissions
        if (answeredParticipants.contains(participantId)) {
            clock.tick();
            logEvent("Duplicate Answer Rejected: " + participantId);
            throw new RemoteException("Answer already submitted");
        }

        // Record submission and detect concurrent submissions
        int clientTimestamp = answer.getTimestamp();
        int lastSentToThisClient =
                lastBroadcastSentClock.getOrDefault(participantId, 0);

        for (Map.Entry<String, Integer> entry : submissionTimestamps.entrySet()) {
            String otherId = entry.getKey();
            int otherTs = entry.getValue();
            if (lastSentToThisClient == 0 || clientTimestamp <= lastSentToThisClient) {
                logEvent(
                        "Concurrent Answer Detected: " + participantId
                        + " (ts=" + clientTimestamp + ") with "
                        + otherId + " (ts=" + otherTs + ")"
                );
            }
        }

        answeredParticipants.add(participantId);
        submissionTimestamps.put(participantId, clientTimestamp);

        String[] parts = answer.getContent().split("\\|", 2);

        if (parts.length != 2 || !parts[0].equals("1")) {
            clock.tick();
            logEvent("Invalid Answer Format: " + participantId);
            throw new RemoteException("Invalid answer format");
        }

        String submittedAnswer = parts[1].trim();

        // Internal validation event
        clock.tick();

        boolean correct =
                submittedAnswer.equalsIgnoreCase(correctAnswer);

        logEvent("Answer Validated: " + participantId);

        // Update score
        if (correct) {

            scores.put(
                    participantId,
                    scores.get(participantId) + 10
            );

        }

        clock.tick();

        logEvent(
                "Score Updated: " + participantId
                + " = " + scores.get(participantId)
        );

        // Notify all connected participants
        broadcastScores();
    }

    // 4. Broadcast score updates
    private void broadcastScores() {

        for (String participantId : participants.keySet()) {

            QuizClientCallback callback =
                    participants.get(participantId);

            try {

                int timestamp = clock.sendEvent();

                Message update = new Message(
                        "SERVER",
                        participantId + "|" + scores.get(participantId),
                        timestamp
                );

                callback.receiveScoreUpdate(update);

                lastBroadcastSentClock.put(participantId, timestamp);

                logEvent("Score Update Sent to " + participantId);

            } catch (RemoteException e) {

                System.out.println(
                        "Unable to notify " + participantId
                );
            }
        }
    }

    // 5. Retrieve individual score
    @Override
    public synchronized int getScore(
            String participantId) throws RemoteException {

        if (!scores.containsKey(participantId)) {
            throw new RemoteException("Unknown participant");
        }

        clock.tick();

        logEvent("Score Requested: " + participantId);

        return scores.get(participantId);
    }

    // 6. Retrieve event log
    @Override
    public synchronized List<Event> getEventLog()
            throws RemoteException {

        clock.tick();

        logEvent("Event Log Requested");

        List<Event> sortedEvents = new ArrayList<>(eventLog);

        // Deterministic display ordering
        sortedEvents.sort(
                Comparator.comparingInt(Event::getTimestamp)
                        .thenComparing(Event::getProcessId)
                        .thenComparing(Event::getDescription)
        );

        return sortedEvents;
    }
}
