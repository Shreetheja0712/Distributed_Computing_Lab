
import java.rmi.registry.*;

public class Client {

    public static void main(String[] args) {

        try {

            Registry registry = LocateRegistry.getRegistry("localhost", 1099);

            Hello obj = (Hello) registry.lookup("HelloService");

            String response = obj.sayHello();

            System.out.println(response);

        }
        catch (Exception e) {

            System.out.println(e);

        }
    }
}