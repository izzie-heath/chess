package ui;

import chess.*;
import client.ServerMessageObserver;
import model.GameData;
import client.ResponseException;
import client.ServerFacade;
import register.RegisterResult;
import chess.listgames.ListGamesResult;
import login.LoginResult;

import java.util.*;

import client.websocket.WebSocketFacade;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

public class ChessClient implements ServerMessageObserver {
    private final ServerFacade server;
    private State state = State.SIGNEDOUT;
    private String authToken = null;
    private List<GameData> gameList = new ArrayList<>();
    private final String serverUrl;
    private WebSocketFacade ws;
    private ChessGame currentGame;
    private int currentGameID;
    private ChessGame.TeamColor playerColor;
    private boolean confirmingResign = false;

    public ChessClient(int port) throws ResponseException {
        server = new ServerFacade(port);
        this.serverUrl = "http://localhost:" + port;
    }

    public void run() {
        System.out.println("Welcome to 240 Chess! Type help to get started.");
        Scanner scanner = new Scanner(System.in);
        var result = "";
        while (!result.equals("quit")) {
            System.out.print("\n[" + state + "] >>> ");
            String nextLine = scanner.nextLine();
            result = eval(nextLine);
            if (!result.equals("quit")) {
                System.out.print(result);
            }
        }
        System.out.println("Bye bye!");
    }

    public String eval(String input) {
        String[] tokens = input.toLowerCase().split(" ");
        String cmd = tokens[0].toLowerCase();
        String[] params = Arrays.copyOfRange(tokens, 1, tokens.length);
        if(confirmingResign){
            return confirmingResign(cmd);
        }
        if (state == State.GAMEPLAY) {
            return switch (cmd) {
                case "redraw" -> drawCurrentBoard();
                case "leave" -> leaveGame();
                case "move" -> makeMove(params);
                case "resign" -> askResign();
                case "highlight" -> highlight(params);
                default -> help();
            };
        } else {
            return switch (cmd) {
                case "quit" -> "quit";
                case "login" -> login(params);
                case "register" -> register(params);
                case "logout" -> logout();
                case "create" -> create(params);
                case "list" -> list();
                case "play", "join" -> play(params);
                case "observe" -> observe(params);
                default -> help();
            };
        }
    }

    public String help() {
        if (state == State.SIGNEDOUT) {
            return """
                    register <USERNAME> <PASSWORD> <EMAIL> - to create an account
                    login <USERNAME> <PASSWORD> - to play chess
                    quit - playing chess
                    help - with possible commands
                    """;
        } else if (state == State.SIGNEDIN) {
            return """
                    create <NAME> - a game
                    list - games
                    join <ID> [WHITE|BLACK] - a game
                    observe <ID> a game
                    logout - when you are done
                    quit - playing chess
                    help - with possible commands
                    """;
        } else {
            return """
                    redraw - redraw the chess board
                    leave - leave the game
                    move <FROM> <TO> - make a move, like 'move e2 e4'
                    resign - forfeit the game
                    highlight <SQUARE> - show the legal moves for a piece
                    help - with possible commands
                    """;
        }
    }

    private String register(String[] params) {
        if (state != State.SIGNEDOUT) {
            return "Error: You're already logged in!\n";
        }
        if (params.length != 3) {
            return "Error: Register takes 3 arguments (register <USERNAME> <PASSWORD> <EMAIL>).\n";
        }
        try {
            RegisterResult registerResult = server.register(params[0], params[1], params[2]);
            authToken = registerResult.authToken();
            state = State.SIGNEDIN;
            return "Registered and logged in as " + registerResult.username() + ".\n";
        } catch (ResponseException e) {
            return "Registration failed: " + e.getMessage() + "\n";
        }
    }

    private String login(String[] params) {
        if (state != State.SIGNEDOUT) {
            return "Error: You're already logged in!\n";
        }
        if (params.length != 2) {
            return "Error: Login takes 2 arguments (login <USERNAME> <PASSWORD>).\n";
        }
        try {
            LoginResult loginResult = server.login(params[0], params[1]);
            authToken = loginResult.authToken();
            state = State.SIGNEDIN;
            return "Logged in as " + loginResult.username() + ".\n";
        } catch (ResponseException e) {
            return "Login failed: " + e.getMessage() + "\n";
        }
    }

    private String logout() {
        if (state == State.SIGNEDOUT) {
            return "Error: You're not logged in!\n";
        }
        try {
            server.logout(authToken);
            authToken = null;
            state = State.SIGNEDOUT;
            return "Logged out.\n";
        } catch (ResponseException e) {
            return "Logout failed: " + e.getMessage() + "\n";
        }
    }

    private String create(String[] params) {
        if (state == State.SIGNEDOUT) {
            return "Error: You're not logged in!\n";
        }
        try {
            server.createGame(authToken, params[0]);
            return "Created game '" + params[0] + "'.\n";
        } catch (ResponseException e) {
            return "Create game failed: " + e.getMessage() + "\n";
        }
    }

    private String list() {
        if (state == State.SIGNEDOUT) {
            return "Error: You're not logged in!\n";
        }
        try {
            ListGamesResult listGamesResult = server.listGames(authToken);
            gameList = new ArrayList<>(listGamesResult.games());
            if (gameList.isEmpty()) {
                return "No games created yet.";
            } else {
                String str = "";
                for (int i = 0; i < gameList.size(); i++) {
                    int num = i + 1;
                    str += num + ". " + gameList.get(i).gameName()
                            + "   White: " + gameList.get(i).whiteUsername() + "   Black: " + gameList.get(i).blackUsername() + "\n";
                }
                return str;
            }
        } catch (ResponseException e) {
            return "List games failed: " + e.getMessage() + "\n";
        }
    }

    private String play(String[] params) {
        if (state == State.SIGNEDOUT) {
            return "Error: You're not logged in!\n";
        }
        if (params.length != 2) {
            return "Error: Play takes 2 arguments (play <NUMBER> <WHITE|BLACK>).\n";
        }
        try {
            int gameNumber = Integer.parseInt(params[0]);
            if (gameNumber < 1 || gameNumber > gameList.size()) {
                return "Error: That game does not exist.\n";
            }
        } catch (NumberFormatException e) {
            return "Error: Please enter a game number.\n";
        }
        if (!params[1].toUpperCase().equals("WHITE") && !params[1].toUpperCase().equals("BLACK")) {
            return "Error: Color must be white or black\n";
        }
        GameData game = gameList.get(Integer.parseInt(params[0]) - 1);
        try {
            server.joinGame(authToken, game.gameID(), params[1].toUpperCase());
        } catch (ResponseException e) {
            return "Play game failed: " + e.getMessage() + "\n";
        }
        playerColor = ChessGame.TeamColor.valueOf(params[1].toUpperCase());
        return enterWebsocketGame(game, params[1].toUpperCase());
    }

    private String observe(String[] params) {
        if (state == State.SIGNEDOUT) {
            return "Error: You're not logged in!\n";
        }
        if (params.length != 1) {
            return "Error: Observe takes 1 argument (observe <NUMBER>).\n";
        }
        int gameNumber;
        try {
            gameNumber = Integer.parseInt(params[0]);
        } catch (NumberFormatException e) {
            return "Error: Please enter a game number.\n";
        }
        if (gameNumber < 1 || gameNumber > gameList.size()) {
            return "Error: That game does not exist.\n";
        }
        GameData game = gameList.get(gameNumber - 1);
        playerColor = null;
        return enterWebsocketGame(game, null);
    }

    private String enterWebsocketGame(GameData game, String color) {
        try {
            ws = new WebSocketFacade(serverUrl, this);
            ws.connect(authToken, game.gameID());
            currentGameID = game.gameID();
            state = State.GAMEPLAY;
            if (playerColor == null) {
                return "Joined " + game.gameName() + " as an observer!\n";
            } else {
                return "Joined " + game.gameName() + " as " + color + "!\n";
            }
        } catch (ResponseException e) {
            return "Error: " + e.getMessage();
        }
    }

    @Override
    public void notify(ServerMessage m) {
        switch (m.getServerMessageType()) {
            case LOAD_GAME -> {
                currentGame = ((LoadGameMessage) m).getGame();
                System.out.print("\n" + drawCurrentBoard());
            }
            case NOTIFICATION -> System.out.println("\n" + ((NotificationMessage) m).getMessage());
            case ERROR -> System.out.println("\n" + ((ErrorMessage) m).getErrorMessage());
        }
        System.out.print("\n[" + state + "] >>> ");
    }

    private String drawCurrentBoard() {
        ChessGame.TeamColor role;
        if (playerColor == null) {
            role = ChessGame.TeamColor.WHITE;
        } else {
            role = playerColor;
        }
        return BoardDrawer.draw(currentGame.getBoard(), role);
    }

    private String leaveGame() {
        try {
            ws.leave(authToken, currentGameID);
        } catch (ResponseException e) {
            return "Error: Can't leave the game\n";
        }
        ws = null;
        currentGame = null;
        playerColor = null;
        state = State.SIGNEDIN;
        return "You left the game.\n";
    }

    private ChessPosition parseSquare(String square) {
        if (square.length() != 2) {
            return null;
        }
        int c = square.charAt(0) - 'a' + 1;
        int r = square.charAt(1) - '0';
        if (c < 1 || c > 8 || r < 1 || r > 8) {
            return null;
        }
        return new ChessPosition(r, c);
    }

    private String makeMove(String[] params) {
        if (playerColor == null) {
            return "Error: observers can't make moves\n";
        }
        if (params.length == 2 || params.length == 3) {
            ChessPosition start = parseSquare(params[0]);
            ChessPosition end = parseSquare(params[1]);
            if (start == null || end == null) {
                return "Error: squares must be a letter a-h and a number 1-8, like e2.\n";
            }
            if (params.length == 2) {
                try {
                    ws.makeMove(authToken, currentGameID, new ChessMove(start, end, null));
                } catch (ResponseException e) {
                    return "Error: unable to send your move.\n";
                }
            } else {
                try {
                    String promotion = params[2].toLowerCase();
                    ChessPiece.PieceType promotionPiece = switch (promotion) {
                        case "q", "queen" -> ChessPiece.PieceType.QUEEN;
                        case "r", "rook" -> ChessPiece.PieceType.ROOK;
                        case "b", "bishop" -> ChessPiece.PieceType.BISHOP;
                        case "n", "knight" -> ChessPiece.PieceType.KNIGHT;
                        default -> null;
                    };
                    if (promotionPiece == null) {
                        return "Error: invalid promotion piece. Use 'queen', 'rook', 'bishop', or 'knight'.\n";
                    } else {
                        ws.makeMove(authToken, currentGameID, new ChessMove(start, end, promotionPiece));
                    }
                } catch (ResponseException e) {
                    return "Error: unable to send your move.\n";
                }
            }
        } else {
            return "Error: use move <FROM> <TO> [PROMOTION], like 'move e2 e4'\n";
        }
        return "";
    }

    private String askResign(){
        if(playerColor == null){
            return "Error: observers can't resign.\n";
        }
        confirmingResign = true;
        return "Are you sure you want to resign? (yes/no)\n";
    }

    private String confirmingResign(String answer){
        confirmingResign = false;
        if(!answer.equals("yes") && !answer.equals("y")){
            return "Resign cancelled.\n";
        }
        try{
            ws.resign(authToken, currentGameID);
            return "";
        } catch(ResponseException e){
            return "Error: unable to resign.\n";
        }
    }

    private String highlight(String[] params){
        if(params.length != 1){
            return "Error: use highlight <SQUARE>, like 'highlight e2.'\n";
        }
        ChessPosition square = parseSquare(params[0]);
        if(square==null){
            return "Error: squares must be a letter between a-h and a number 1-8.\n";
        }
        if(currentGame.getBoard().getPiece(square) == null){
            return "Error: there's no piece on that square.\n";
        }
        List<ChessPosition> targets = new ArrayList<>();
        for(ChessMove move : currentGame.validMoves(square)){
            targets.add(move.getEndPosition());
        }
        ChessGame.TeamColor perspective;
        if(playerColor == null){
            perspective = ChessGame.TeamColor.WHITE;
        } else{
            perspective = playerColor;
        }
        return BoardDrawer.draw(currentGame.getBoard(), perspective, square, targets);
    }
}
