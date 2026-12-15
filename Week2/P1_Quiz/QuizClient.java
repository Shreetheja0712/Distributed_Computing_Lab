
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class QuizClient {

    private static LamportClock clock;
    private static final List<Event> eventLog =
            new ArrayList<>();

    // Record client-side events
    private static synchronized void logEvent(
            String description) {

        Event event = new Event(
                clock.getProcessId(),
                description,
                clock.getClock()
        );

        eventLog.add(event);
        System.out.println(event);
    }

    // Client callback implementation
    static class ClientCallback
            extends UnicastRemoteObject
            implements QuizClientCallback {

        protected ClientCallback() throws RemoteException {
            super();
        }

        @Override
        public void receiveQuestion(Message message)
                throws RemoteException {

            clock.receiveEvent(message.getTimestamp());

            logEvent("Question Received");

            System.out.println(
                    "\nQUESTION: " + message.getContent()
            );
        }

        @Override
        public void receiveScoreUpdate(Message message)
                throws RemoteException {

            clock.receiveEvent(message.getTimestamp());

            String[] parts = message.getContent().split("\\|", 2);

            if (parts.length == 2) {
                logEvent("Score Update Received");

                System.out.println(
                        "\n[NOTIFICATION] " + parts[0]
                        + " Score: " + parts[1]
                );
            }
        }
    }

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);
        ClientCallback callback = null;

        try {

            System.out.print("Enter Participant ID: ");
            String participantId = scanner.nextLine().trim();

            if (participantId.isEmpty()) {
                System.out.println("Participant ID cannot be empty.");
                return;
            }

            // Step 1: Initialize independent logical clock
            clock = new LamportClock(participantId);

            clock.tick();
            logEvent("Client Initialized");

            // Step 2: Connect to RMI Registry
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            // Step 3: Look up remote quiz service
            QuizService quizService =
                    (QuizService) registry.lookup("QuizService");

            System.out.println("Connected to Quiz Server!");

            // Step 4: Export callback object
            callback = new ClientCallback();

            // Step 5: Register participant
            int joinTimestamp = clock.sendEvent();

            quizService.joinQuiz(
                    participantId,
                    callback,
                    joinTimestamp
            );

            logEvent("Registration Request Sent");

            // Step 6: Request question
            int requestTimestamp = clock.sendEvent();

            Message question = quizService.getQuestion(
                    participantId,
                    requestTimestamp
            );

            // Receive question response
            clock.receiveEvent(question.getTimestamp());

            logEvent("Question Received");

            System.out.println(
                    "\n" + question.getContent().substring(
                            question.getContent().indexOf("|") + 1
                    )
            );

            // Step 7: Submit answer
            System.out.print("\nEnter your answer: ");
            String answer = scanner.nextLine();

            int answerTimestamp = clock.sendEvent();

            Message answerMessage = new Message(
                    participantId,
                    "1|" + answer,
                    answerTimestamp
            );

            logEvent("Answer Submitted");
            quizService.submitAnswer(answerMessage);

            System.out.println("\nAnswer submitted successfully!");

            // Keep client alive to receive score broadcasts and view deterministic results
            while (true) {
                System.out.println("\n===== QUIZ MENU =====");
                System.out.println("1. View My Score");
                System.out.println("2. View Server Event Log (Ordered)");
                System.out.println("3. View Local Client Event Log");
                System.out.println("4. Exit");
                System.out.print("Enter choice: ");

                String choice = scanner.nextLine().trim();

                if (choice.equals("1")) {
                    int score = quizService.getScore(participantId);
                    System.out.println("\nYour Score (" + participantId + "): " + score);
                } else if (choice.equals("2")) {
                    List<Event> serverLog = quizService.getEventLog();
                    System.out.println("\n===== SERVER EVENT LOG (DETERMINISTIC ORDER) =====");
                    for (Event event : serverLog) {
                        System.out.println(event);
                    }
                } else if (choice.equals("3")) {
                    System.out.println("\n===== CLIENT EVENT LOG =====");
                    for (Event event : eventLog) {
                        System.out.println(event);
                    }
                } else if (choice.equals("4")) {
                    break;
                } else {
                    System.out.println("Invalid choice. Try again.");
                }
            }

        } catch (Exception e) {

            System.out.println(
                    "Client Error: " + e.getMessage()
            );

            e.printStackTrace();

        } finally {
            if (callback != null) {
                try {
                    UnicastRemoteObject.unexportObject(callback, true);
                } catch (Exception e) {
                    System.out.println("Callback cleanup failed.");
                }
            }

            scanner.close();
        }
    }
}
