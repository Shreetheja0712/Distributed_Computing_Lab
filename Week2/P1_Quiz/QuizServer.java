
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class QuizServer {

    public static void main(String[] args) {

        try {

            // Step 1: Start RMI Registry
            Registry registry =
                    LocateRegistry.createRegistry(1099);

            System.out.println(
                    "RMI Registry started on port 1099"
            );

            // Step 2: Create remote service
            QuizServiceImpl quizService =
                    new QuizServiceImpl();

            // Step 3: Register remote object
            registry.rebind(
                    "QuizService",
                    quizService
            );

            System.out.println(
                    "Quiz Server is running..."
            );

            System.out.println(
                    "Waiting for participants..."
            );

        } catch (Exception e) {

            System.out.println(
                    "Server Error: " + e.getMessage()
            );

            e.printStackTrace();
        }
    }
}
