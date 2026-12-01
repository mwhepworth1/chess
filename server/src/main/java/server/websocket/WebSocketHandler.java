package server.websocket;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsCloseHandler;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsConnectHandler;
import io.javalin.websocket.WsMessageContext;
import io.javalin.websocket.WsMessageHandler;
import model.AuthData;
import model.GameData;
import org.eclipse.jetty.websocket.api.Session;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final GameDAO gameDAO;
    private final AuthDAO authDAO;
    private final ConnectionManager connections = new ConnectionManager();
    private final Gson gson = new Gson();

    public WebSocketHandler(GameDAO gameDAO, AuthDAO authDAO) {
        this.gameDAO = gameDAO;
        this.authDAO = authDAO;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {

    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        Session session = ctx.session;
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
            if (command == null || command.getCommandType() == null) {
                throw new JsonSyntaxException("missing commandType");
            }
            switch (command.getCommandType()) {
                case CONNECT -> connect(session, command);
                case MAKE_MOVE -> makeMove(session, gson.fromJson(ctx.message(), MakeMoveCommand.class));
                case LEAVE -> leave(session, command);
                case RESIGN -> resign(command);
            }
        } catch (JsonSyntaxException e) {
            connections.send(session, new ErrorMessage("Error: invalid command"));
        } catch (Exception e) {
            connections.send(session, new ErrorMessage("Error: " + e.getMessage()));
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        connections.remove(ctx.session);
    }

    private void connect(Session session, UserGameCommand command) throws Exception {
        AuthData auth = validateAuth(command);
        GameData game = validateGame(command);
        String username = auth.username();

        connections.add(game.gameID(), session);
        connections.send(session, new LoadGameMessage(game.game()));

        String role;
        if (username.equals(game.whiteUsername())) {
            role = "the white player";
        } else if (username.equals(game.blackUsername())) {
            role = "the black player";
        } else {
            role = "an observer";
        }
        connections.broadcast(game.gameID(), new NotificationMessage(username + " joined the game as " + role), session);
    }

    private void leave(Session session, UserGameCommand command) throws Exception {
        AuthData auth = validateAuth(command);
        GameData game = validateGame(command);
        String username = auth.username();

        connections.remove(game.gameID(), session);

        if (username.equals(game.whiteUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), null, game.blackUsername(), game.gameName(), game.game()));
        } else if (username.equals(game.blackUsername())) {
            gameDAO.updateGame(new GameData(game.gameID(), game.whiteUsername(), null, game.gameName(), game.game()));
        }

        connections.broadcast(game.gameID(), new NotificationMessage(username + " left the game"), session);
    }

    private void makeMove(Session session, MakeMoveCommand command) throws Exception {
        AuthData auth = validateAuth(command);
        GameData game = validateGame(command);
        ChessGame chessGame = game.game();

        if (chessGame.isGameOver()) {
            throw new Exception("the game is over");
        }
        ChessGame.TeamColor color = playerColor(auth.username(), game);
        if (color == null) {
            throw new Exception("observers cannot make moves");
        }
        if (color != chessGame.getTeamTurn()) {
            throw new Exception("it is not your turn");
        }
        if (command.getMove() == null) {
            throw new Exception("no move provided");
        }

        ChessMove move = command.getMove();
        chessGame.makeMove(move);

        ChessGame.TeamColor opponent = chessGame.getTeamTurn();
        String opponentName = opponent == ChessGame.TeamColor.WHITE ? game.whiteUsername() : game.blackUsername();
        if (opponentName == null) {
            opponentName = opponent.toString().toLowerCase();
        }
        String status = null;
        if (chessGame.isInCheckmate(opponent)) {
            status = opponentName + " is in checkmate. Game over.";
            chessGame.setGameOver(true);
        } else if (chessGame.isInStalemate(opponent)) {
            status = opponentName + " is in stalemate. Game over.";
            chessGame.setGameOver(true);
        } else if (chessGame.isInCheck(opponent)) {
            status = opponentName + " is in check";
        }

        gameDAO.updateGame(game);

        connections.broadcast(game.gameID(), new LoadGameMessage(chessGame), null);
        String description = auth.username() + " moved " + squareName(move.getStartPosition())
                + " to " + squareName(move.getEndPosition());
        connections.broadcast(game.gameID(), new NotificationMessage(description), session);
        if (status != null) {
            connections.broadcast(game.gameID(), new NotificationMessage(status), null);
        }
    }

    private void resign(UserGameCommand command) throws Exception {
        AuthData auth = validateAuth(command);
        GameData game = validateGame(command);
        ChessGame chessGame = game.game();

        if (playerColor(auth.username(), game) == null) {
            throw new Exception("observers cannot resign");
        }
        if (chessGame.isGameOver()) {
            throw new Exception("the game is already over");
        }

        chessGame.setGameOver(true);
        gameDAO.updateGame(game);

        connections.broadcast(game.gameID(), new NotificationMessage(auth.username() + " resigned. Game over."), null);
    }

    private String squareName(ChessPosition position) {
        return "" + (char) ('a' + position.getColumn() - 1) + position.getRow();
    }

    private ChessGame.TeamColor playerColor(String username, GameData game) {
        if (username.equals(game.whiteUsername())) {
            return ChessGame.TeamColor.WHITE;
        }
        if (username.equals(game.blackUsername())) {
            return ChessGame.TeamColor.BLACK;
        }
        return null;
    }

    private AuthData validateAuth(UserGameCommand command) throws Exception {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            throw new Exception("unauthorized");
        }
        return auth;
    }

    private GameData validateGame(UserGameCommand command) throws Exception {
        if (command.getGameID() == null) {
            throw new Exception("bad game ID");
        }
        GameData game = gameDAO.getGame(command.getGameID());
        if (game == null) {
            throw new Exception("bad game ID");
        }
        return game;
    }
}
