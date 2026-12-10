package server.websocket;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import chess.InvalidMoveException;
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
import websocket.commands.MakeMoveCommand;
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
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
                    makeMove(c, authData.username(), gameData, moveCommand.getMove());
                }
                case LEAVE -> leave(c, authData.username(), gameData);
                case RESIGN -> resign(c, authData.username(), gameData);
            }
        } catch (DataAccessException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx){}

    private ChessGame.TeamColor getPlayerColor(String username, GameData gameData) {
        if (username.equals(gameData.whiteUsername())) {
            return ChessGame.TeamColor.WHITE;
        } else if (username.equals(gameData.blackUsername())) {
            return ChessGame.TeamColor.BLACK;
        }
        return null;
    }

    private void connect(Connection c, String username, GameData gameData) throws IOException{
        connections.add(gameData.gameID(), c, username);
        connections.send(c, new LoadGameMessage((gameData.game())));
        ChessGame.TeamColor role = getPlayerColor(username, gameData);
        String message;
        if(role == null){
            message = username + " joined the game as OBSERVER.";
        } else{
            String roleString = role.toString();
            message = username + " joined the game as " + roleString + ".";

        }
        connections.broadcast(gameData.gameID(), c, new NotificationMessage(message));
    }

    private void makeMove(Connection c, String username, GameData gameData, ChessMove move) throws DataAccessException {
        if(gameData.game().isGameOver()){
            connections.send(c, new ErrorMessage("Error: the game is over"));
            return;
        }
        ChessGame.TeamColor role = getPlayerColor(username, gameData);
        if(role == null){
            connections.send(c, new ErrorMessage("Error: you are not currently a player"));
            return;
        }
        if(gameData.game().getTeamTurn() != role){
            connections.send(c, new ErrorMessage("Error: it is not your turn!"));
            return;
        }
        try{
            gameData.game().makeMove(move);
        } catch(InvalidMoveException e){
            connections.send(c, new ErrorMessage("Error: invalid move exception"));
            return;
        }
        ChessGame.TeamColor opponentRole;
        String opponentUsername;
        if(role == ChessGame.TeamColor.WHITE){
            opponentRole = ChessGame.TeamColor.BLACK;
            opponentUsername = gameData.blackUsername();
        } else{
            opponentRole = ChessGame.TeamColor.WHITE;
            opponentUsername = gameData.whiteUsername();
        }
        if(gameData.game().isInCheckmate(opponentRole) || gameData.game().isInStalemate(opponentRole)){
            gameData.game().setGameOver(true);
        }
        data.updateGame(gameData);

        connections.broadcast(gameData.gameID(), null, new LoadGameMessage(gameData.game()));
        String moveText = username + " moved " + squareName(move.getStartPosition()) + " to " + squareName(move.getEndPosition());
        connections.broadcast(gameData.gameID(), c, new NotificationMessage(moveText));        String status = null;
        if (gameData.game().isInCheckmate(opponentRole)) {
            status = opponentRole.name() + " is in checkmate. " + username + " wins!";
        } else if (gameData.game().isInStalemate(opponentRole)) {
            status = "Stalemate! The game is a tie.";
        } else if (gameData.game().isInCheck(opponentRole)) {
            status = opponentRole.name() + " is in check";
        }
        if (status != null) {
            connections.broadcast(gameData.gameID(), null, new NotificationMessage(status));
        }
    }

    private void leave(Connection c, String username, GameData gameData) throws IOException, DataAccessException {
        if(getPlayerColor(username, gameData) != null){
            if(getPlayerColor(username, gameData) == ChessGame.TeamColor.WHITE){
                data.updateGame(new GameData(gameData.gameID(), null, gameData.blackUsername(), gameData.gameName(), gameData.game()));
            } else {
                data.updateGame(new GameData(gameData.gameID(), gameData.whiteUsername(), null, gameData.gameName(), gameData.game()));
            }
        }
        connections.remove(gameData.gameID(), c);
        connections.broadcast(gameData.gameID(), c, new NotificationMessage(username + " left the game."));
    }

    private void resign(Connection c, String username, GameData gameData) throws IOException, DataAccessException {
        if(getPlayerColor(username, gameData) == null){
            connections.send(c, new ErrorMessage("Error: observers can't resign!"));
            return;
        }
        if(gameData.game().isGameOver()){
            connections.send(c, new ErrorMessage("Error: the game is over"));
            return;
        }
        gameData.game().setGameOver(true);
        data.updateGame(gameData);
        connections.broadcast(gameData.gameID(), null, new NotificationMessage(username + " resigned from the game."));
    }

    private String squareName(ChessPosition position) {
        char column = (char) ('a' + position.getColumn() - 1);
        return "" + column + position.getRow();
    }
}
