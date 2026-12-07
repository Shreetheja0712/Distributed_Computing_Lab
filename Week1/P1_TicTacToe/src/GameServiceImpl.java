import java.rmi.server.*;
import java.util.UUID;


import java.rmi.*;

public class GameServiceImpl extends UnicastRemoteObject implements GameService {
    private char[][] board = new char[3][3];
    private String player1Id ;
    private String player2Id ;

    private String player1Name;
    private String player2Name;

    private char player1Symbol = 'X';
    private char player2Symbol = 'O';

    private char currentPlayer = 'X';
    private String status = "WAITING";

    public GameServiceImpl() throws RemoteException {
        super();

        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                board[i][j] = ' ';
            }
        }
    }

    public synchronized String registerPlayer(String playerName) throws RemoteException {
        if(status.equals("WAITING")){
            if(player1Id == null){
                player1Id = UUID.randomUUID().toString();
                player1Name = playerName;

                return player1Id;
            }
            else if (player2Id == null) {
                player2Id = UUID.randomUUID().toString();
                player2Name = playerName;
                status = "IN_PROGRESS";
                return player2Id;
            }
        }
        return null;
    }

    public synchronized char getcurrentPlayer() throws RemoteException {
        return currentPlayer;
    }

    public synchronized String getPlayerName(String playerId) throws RemoteException {
        if (playerId.equals(player1Id)) {
            return player1Name;
        } else if (playerId.equals(player2Id)) {
            return player2Name;
        }
        return null;
    }

    public synchronized char getPlayerSymbol(String playerId) throws RemoteException {
        if (playerId.equals(player1Id)) {
            return player1Symbol;
        } else if (playerId.equals(player2Id)) {
            return player2Symbol;
        }
        return ' ';
    }

    public synchronized char[][] getBoard() throws RemoteException {
        return board;
    }
    public synchronized String getStatus() throws RemoteException {
        return status;
    }

    public synchronized String makeMove(String playerId, int row, int col) throws RemoteException {
        if (status.equals("IN_PROGRESS")) {
            char symbol;
            if(playerId.equals(player1Id)){
                symbol = player1Symbol;
            } else if (playerId.equals(player2Id)) {
                symbol = player2Symbol;
            } else {
                return "Invalid player ID.";
            }
            String playerName = getPlayerName(playerId);
            if (symbol == getcurrentPlayer()) {
                if (row >= 0 && row < 3 && col >= 0 && col < 3 && board[row][col] == ' ') {
                    board[row][col] = symbol;

                    if (checkWin(symbol)) {
                        status = (symbol == 'X') ? "X_WON" : "O_WON";
                        return "Player " + playerName + " wins!";
                    } else if (isBoardFull()) {
                        status = "DRAW";
                        return "It's a draw!";
                    } else {
                        currentPlayer = (currentPlayer == 'X') ? 'O' : 'X';
                        return "Move accepted. Next player's turn.";
                    }
                } else {
                    return "INVALID_MOVE";
                }
            } else {
                return "It's not your turn.";
            }
        } else {
            return "Game is not in progress.";
        }
    }

    private boolean checkWin(char symbol) {
        for (int i = 0; i < 3; i++) {
            if (board[i][0] == symbol && board[i][1] == symbol && board[i][2] == symbol) {
                return true;
            }
            if (board[0][i] == symbol && board[1][i] == symbol && board[2][i] == symbol) {
                return true;
            }
        }
        if (board[0][0] == symbol && board[1][1] == symbol && board[2][2] == symbol) {
            return true;
        }
        if (board[0][2] == symbol && board[1][1] == symbol && board[2][0] == symbol) {
            return true;
        }
        return false;
    }
    private boolean isBoardFull() {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (board[i][j] == ' ') {
                    return false;
                }
            }
        }
        return true;
    }
}
