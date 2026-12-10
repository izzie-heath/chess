package client.websocket;

import chess.ChessMove;
import client.ResponseException;
import client.ServerMessageObserver;
import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;
import java.io.IOException;
import java.net.URI;

public class WebSocketFacade extends Endpoint {
    private final Session session;
    private final Gson gson = new Gson();

    public WebSocketFacade(String url, ServerMessageObserver serverMessageObserver) throws ResponseException{
        try{
            URI socketURI = new URI(url.replace("http", "ws") + "/ws");
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, socketURI);
            this.session.addMessageHandler(String.class, message ->{
                try{
                    serverMessageObserver.notify(parseMessage(message));
                } catch(Exception e){
                    System.out.println("Error: " + e.getMessage());
                }
            });
        } catch (Exception e){
            throw new ResponseException("Error: " + e.getMessage());
        }
    }


    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {
    }

    public void connect(String auth, int gameID) throws ResponseException{
        try{
            this.session.getBasicRemote().sendText(new Gson().toJson(new UserGameCommand(UserGameCommand.CommandType.CONNECT, auth, gameID)));
        } catch (IOException e) {
            throw new ResponseException("Error: " + e.getMessage());
        }
    }

    public void makeMove(String auth, int gameID, ChessMove move) throws ResponseException{
        try{
            this.session.getBasicRemote().sendText(new Gson().toJson(new MakeMoveCommand(auth, gameID, move)));
        } catch (IOException e) {
            throw new ResponseException("Error: " + e.getMessage());
        }
    }

    public void leave(String auth, int gameID) throws ResponseException{
        try{
            this.session.getBasicRemote().sendText(new Gson().toJson(new UserGameCommand(UserGameCommand.CommandType.LEAVE, auth, gameID)));
        } catch (IOException e) {
            throw new ResponseException("Error: " + e.getMessage());
        }
    }

    public void resign(String auth, int gameID) throws ResponseException{
        try{
            this.session.getBasicRemote().sendText(new Gson().toJson(new UserGameCommand(UserGameCommand.CommandType.RESIGN, auth, gameID)));
        } catch (IOException e) {
            throw new ResponseException("Error: " + e.getMessage());
        }
    }

    private ServerMessage parseMessage(String json) {
        ServerMessage base = gson.fromJson(json, ServerMessage.class);
        return switch (base.getServerMessageType()) {
            case LOAD_GAME -> gson.fromJson(json, LoadGameMessage.class);
            case ERROR -> gson.fromJson(json, ErrorMessage.class);
            case NOTIFICATION -> gson.fromJson(json, NotificationMessage.class);
        };
    }
}
