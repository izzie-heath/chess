package server;

import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import dataaccess.MemoryDataAccess;
import dataaccess.sql.SqlDataAccess;
import io.javalin.*;
import service.ClearService;
import service.GameService;
import service.UserService;
import server.websocket.WebSocketHandler;

public class Server {

    private final Javalin javalin;

    public Server() {
        javalin = Javalin.create(config -> config.staticFiles.add("web"));

        // Register your endpoints and exception handlers here.
        DataAccess data;
        try {
            data = new SqlDataAccess();
        } catch (DataAccessException e) {
            throw new RuntimeException("Unable to set up the database: " + e.getMessage(), e);
        }
        ClearService clearService = new ClearService(data);
        ClearHandler clearHandler = new ClearHandler(clearService);
        javalin.delete("/db", clearHandler::handle);

        UserService userService = new UserService(data);
        RegisterHandler registerHandler = new RegisterHandler(userService);
        javalin.post("/user", registerHandler::handle);

        LoginHandler loginHandler = new LoginHandler(userService);
        javalin.post("/session", loginHandler::handle);

        LogoutHandler logoutHandler = new LogoutHandler(userService);
        javalin.delete("/session", logoutHandler::handle);

        GameService gameService = new GameService(data);
        CreateGameHandler createGameHandler = new CreateGameHandler(gameService);
        javalin.post("/game", createGameHandler::handle);

        ListGamesHandler listGamesHandler = new ListGamesHandler(gameService);
        javalin.get("/game", listGamesHandler::handle);

        JoinGameHandler joinGameHandler = new JoinGameHandler(gameService);
        javalin.put("/game", joinGameHandler::handle);

        WebSocketHandler webSocketHandler = new WebSocketHandler(data);
        javalin.ws("/ws", ws -> {
            ws.onConnect(webSocketHandler);
            ws.onMessage(webSocketHandler);
            ws.onClose(webSocketHandler);
        });
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }
}
