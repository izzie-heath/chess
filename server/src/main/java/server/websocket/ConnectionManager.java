package server.websocket;

import java.io.IOException;
import java.util.Map;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import websocket.messages.ServerMessage;
import com.google.gson.Gson;

public class ConnectionManager {
    private final Map<Integer, Map<Connection, String>> games = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public void add(int gameID, Connection c, String username){
        Map<Connection, String> connections = games.get(gameID);
        if(connections == null){
            connections = new ConcurrentHashMap<>();
            games.put(gameID, connections);
        }
        connections.put(c, username);
    }

    public void remove(int gameID, Connection c){
        Map<Connection, String> connections = games.get(gameID);
        if(connections != null){
            connections.remove(c);
        }
    }

    public void send(Connection c, ServerMessage m) throws IOException {
        if(c.isOpen()){
            c.send(gson.toJson(m));
        }
    }

    public void broadcast(int gameID, Connection excludeConnection, ServerMessage m) throws IOException {
        Map<Connection, String> connections = games.get(gameID);
        if(connections == null){
            return;
        } else {
            for(Connection c : connections.keySet()){
                if(!connections.equals(excludeConnection)){
                    send(c, m);
                }
            }
        }
    }
}
