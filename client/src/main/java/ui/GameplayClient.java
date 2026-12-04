package ui;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.ResponseException;
import client.websocket.ServerMessageObserver;
import client.websocket.WebsocketCommunicator;
import model.GameData;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static ui.EscapeSequences.RESET_TEXT_COLOR;
import static ui.EscapeSequences.SET_TEXT_COLOR_BLUE;

public class GameplayClient implements Client, ServerMessageObserver {

    private final int port;
    private final ClientSession session;
    private final Scanner scanner;

    private WebsocketCommunicator ws = null;
    private int gameID;
    private ChessGame.TeamColor playerColor;
    private volatile ChessGame currentGame;

    public GameplayClient(int port, ClientSession session, Scanner scanner) {
        this.port = port;
        this.session = session;
        this.scanner = scanner;
    }

    public boolean isInGame() {
        return ws != null;
    }

    public void enterGame(GameData game, ChessGame.TeamColor color) {
        try {
            WebsocketCommunicator communicator = new WebsocketCommunicator(port, this);
            gameID = game.gameID();
            playerColor = color;
            currentGame = null;
            ws = communicator;
            communicator.connect(session.authToken(), gameID);
        } catch (ResponseException e) {
            ws = null;
            ErrorPrinter.printFriendly(e);
        }
    }

    @Override
    public String prompt() {
        String role = (playerColor == null) ? "OBSERVING" : playerColor.toString();
        return "[" + session.username() + " - " + role + "]";
    }

    @Override
    public boolean handle(String[] words) {
        switch (words[0].toLowerCase()) {
            case "help" -> printHelp();
            case "redraw" -> redrawBoard();
            case "highlight" -> highlightMoves(words);
            case "move" -> makeMove(words);
            case "resign" -> resign();
            case "leave" -> leaveGame();
            default -> ErrorPrinter.print("Unknown command. Type help to see what you can do.");
        }
        return true;
    }

    private void printHelp() {
        System.out.println("  redraw - redraw the chess board");
        System.out.println("  highlight <SQUARE> - show legal moves for the piece on a square, e.g. highlight e2");
        if (playerColor != null) {
            System.out.println("  move <FROM> <TO> [PROMOTION] - make a move, e.g. move e2 e4 or move e7 e8 queen");
            System.out.println("  resign - give up the game");
        }
        System.out.println("  leave - leave the game");
        System.out.println("  help - show this list");
    }

    private void makeMove(String[] words) {
        if (playerColor == null) {
            ErrorPrinter.print("Observers can't make moves.");
            return;
        }
        if (words.length != 3 && words.length != 4) {
            ErrorPrinter.print("Usage: move <FROM> <TO> [PROMOTION], e.g. move e2 e4");
            return;
        }
        ChessGame game = loadedGame();
        if (game == null) {
            return;
        }
        ChessPosition start = InputParser.parseSquare(words[1]);
        ChessPosition end = InputParser.parseSquare(words[2]);
        if (start == null || end == null) {
            ErrorPrinter.print("Squares must be a letter a-h and a number 1-8, like e2.");
            return;
        }

        ChessPiece.PieceType promotion = null;
        if (words.length == 4) {
            promotion = InputParser.parsePromotion(words[3]);
            if (promotion == null) {
                ErrorPrinter.print("Promotion piece must be queen, rook, bishop, or knight.");
                return;
            }
        } else if (isPromotingPawn(game, start, end)) {
            ErrorPrinter.print("Your pawn is promoting. Add a piece, e.g. move "
                    + words[1].toLowerCase() + " " + words[2].toLowerCase() + " queen");
            return;
        }

        try {
            ws.makeMove(session.authToken(), gameID, new ChessMove(start, end, promotion));
        } catch (ResponseException e) {
            ErrorPrinter.printFriendly(e);
        }
    }

    private boolean isPromotingPawn(ChessGame game, ChessPosition start, ChessPosition end) {
        ChessPiece piece = game.getBoard().getPiece(start);
        return piece != null
                && piece.getPieceType() == ChessPiece.PieceType.PAWN
                && (end.getRow() == 1 || end.getRow() == 8);
    }

    private void resign() {
        if (playerColor == null) {
            ErrorPrinter.print("Observers can't resign.");
            return;
        }
        if (!confirm("Are you sure you want to resign? (yes/no) ")) {
            System.out.println("Resign cancelled.");
            return;
        }

        try {
            ws.resign(session.authToken(), gameID);
        } catch (ResponseException e) {
            ErrorPrinter.printFriendly(e);
        }
    }

    private boolean confirm(String question) {
        System.out.print(question);
        if (!scanner.hasNextLine()) {
            return false;
        }
        String answer = scanner.nextLine().trim().toLowerCase();
        return answer.equals("yes") || answer.equals("y");
    }

    private void leaveGame() {
        try {
            ws.leave(session.authToken(), gameID);
            ws.close();
        } catch (ResponseException e) {
            ErrorPrinter.printFriendly(e);
        }
        ws = null;
        playerColor = null;
        currentGame = null;
        System.out.println("You left the game.");
    }

    private void redrawBoard() {
        ChessGame game = loadedGame();
        if (game != null) {
            BoardPrinter.drawBoard(game.getBoard(), boardPerspective());
        }
    }

    private void highlightMoves(String[] words) {
        if (words.length != 2) {
            ErrorPrinter.print("Usage: highlight <SQUARE>, e.g. highlight e2");
            return;
        }
        ChessGame game = loadedGame();
        if (game == null) {
            return;
        }
        ChessPosition position = InputParser.parseSquare(words[1]);
        if (position == null) {
            ErrorPrinter.print("\"" + words[1] + "\" is not a square. Use a letter a-h and a number 1-8, like e2.");
            return;
        }
        if (game.getBoard().getPiece(position) == null) {
            ErrorPrinter.print("There's no piece on " + words[1].toLowerCase() + ".");
            return;
        }

        List<ChessPosition> targets = new ArrayList<>();
        for (ChessMove move : game.validMoves(position)) {
            targets.add(move.getEndPosition());
        }
        BoardPrinter.drawBoard(game.getBoard(), boardPerspective(), position, targets);
        if (targets.isEmpty()) {
            System.out.println("That piece has no legal moves.");
        }
    }

    private ChessGame loadedGame() {
        ChessGame game = currentGame;
        if (game == null) {
            ErrorPrinter.print("The board hasn't loaded yet.");
        }
        return game;
    }

    private ChessGame.TeamColor boardPerspective() {
        return (playerColor == ChessGame.TeamColor.BLACK) ? ChessGame.TeamColor.BLACK : ChessGame.TeamColor.WHITE;
    }

    @Override
    public void notify(ServerMessage message) {
        System.out.println();
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                currentGame = ((LoadGameMessage) message).getGame();
                redrawBoard();
            }
            case NOTIFICATION -> System.out.println(SET_TEXT_COLOR_BLUE
                    + ((NotificationMessage) message).getMessage() + RESET_TEXT_COLOR);
            case ERROR -> ErrorPrinter.print(((ErrorMessage) message).getErrorMessage());
        }
        printPrompt();
    }
}
