import java.rmi.registry.*;

public class GameServer {
    public static void main(String[] args) {
        try{
            Registry registry = LocateRegistry.createRegistry(1099);

            GameServiceImpl obj = new GameServiceImpl();

            registry.rebind("GameService", obj);

            System.out.println("Tic Tac Toe Game Server is running...");
            System.out.println("Waiting for players to join the game...");

        }
        catch(Exception e){
            System.out.println(e);
        }
    }
}
