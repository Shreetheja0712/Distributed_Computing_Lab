import java.rmi.registry.*;

public class Server {
    public static void main(String[] args) {
        try{
            Registry registry = LocateRegistry.createRegistry(1099);

            HelloImpl obj = new HelloImpl();

            registry.rebind("HelloService", obj);

            System.out.println("RMI server started..");

        }
        catch(Exception e){
            System.out.println(e);
        }
    }
}
