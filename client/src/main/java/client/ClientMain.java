package client;

import chess.*;
import ui.ChessClient;

public class ClientMain {
    public static void main(String[] args) throws ResponseException {
        new ChessClient(8080).run();
    }
}
