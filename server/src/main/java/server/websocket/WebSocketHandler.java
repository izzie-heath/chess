package server.websocket;

import com.google.gson.Gson;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import model.*;
import websocket.commands.UserGameCommand;
import websocket.messages.*;
import java.io.IOException;


public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler{
    private final ConnectionManager connections = new ConnectionManager();
    private final DataAccess data;
    private final Gson gson = new Gson();

    public WebSocketHandler(DataAccess data){
        this.data = data;
    }

    @Override
    public void handleConnect(WsConnectContext ctx){
        System.out.println("Websocket connected!!");
        ctx.enableAutomaticPings();
    }

    @Override
    public void handleMessage(WsMessageContext ctx) throws IOException {
        Connection c = new SessionConnection(ctx.session);
        try{
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
            AuthData authData = data.getAuth(command.getAuthToken());
            GameData gameData = data.getGame(command.getGameID());
            if(authData == null || gameData == null){
                connections.send(c, new ErrorMessage("Error: invalid auth or gameID"));
                return;
            }
            switch(command.getCommandType()){
                case CONNECT -> connect(c, authData.username(), gameData);
            }
        } catch (DataAccessException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx){}

    private void connect(Connection c, String username, GameData gameData) throws IOException{
        connections.add(gameData.gameID(), c, username);
        connections.send(c, new LoadGameMessage((gameData.game())));
        String role;
        if(username.equals(gameData.whiteUsername())){
            role = "WHITE";
        } else if(username.equals(gameData.blackUsername())){
            role = "BLACK";
        } else{
            role = "OBSERVER";
        }
        String message = username + " joined the game as " + role;
        connections.broadcast(gameData.gameID(), c, new NotificationMessage(message));
    }
}
