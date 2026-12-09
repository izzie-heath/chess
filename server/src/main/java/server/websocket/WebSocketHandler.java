package server.websocket;

import com.google.gson.Gson;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import model.Pet;
import service.PetEventObserver;
import webSocketMessages.Action;
import webSocketMessages.Notification;

//public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler{
//
//}
