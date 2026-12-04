package ui;

import chess.ChessGame;
import client.ResponseException;
import client.ServerFacade;
import model.CreateGameRequest;
import model.GameData;
import model.JoinGameRequest;
import model.ListGamesResult;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PostloginClient implements Client {

    private final ServerFacade facade;
    private final ClientSession session;
    private final GameplayClient gameplay;
    // games from the most recent "list", so "play 2" can find the real game ID
    private List<GameData> lastListedGames = null;

    public PostloginClient(ServerFacade facade, ClientSession session, GameplayClient gameplay) {
        this.facade = facade;
        this.session = session;
        this.gameplay = gameplay;
    }

    @Override
    public String prompt() {
        return "[" + session.username() + "]";
    }

    @Override
    public boolean handle(String[] words) {
        switch (words[0].toLowerCase()) {
            case "help" -> printHelp();
            case "logout" -> logout();
            case "create" -> createGame(words);
            case "list" -> listGames();
            case "play" -> playGame(words);
            case "observe" -> observeGame(words);
            case "quit" -> {
                quietlyLogOut();
                return false;
            }
            default -> ErrorPrinter.print("Unknown command. Type help to see what you can do.");
        }
        return true;
    }

    private void printHelp() {
        System.out.println("  create <NAME> - create a new game");
        System.out.println("  list - list all games");
        System.out.println("  play <NUMBER> <WHITE|BLACK> - join a game");
        System.out.println("  observe <NUMBER> - watch a game");
        System.out.println("  logout - log out");
        System.out.println("  quit - exit the program");
        System.out.println("  help - show this list");
    }

    private void logout() {
        try {
            facade.logout(session.authToken());
            System.out.println("Logged out.");
        } catch (ResponseException e) {
            if (e.getStatusCode() == 401) {
                System.out.println("Logged out.");  // session was already gone on the server
            } else {
                ErrorPrinter.printFriendly(e);
            }
        }
        // clear local state either way so the user isn't stuck logged in
        endSession();
    }

    // Log out quietly on the way out so the session doesn't linger on the server
    private void quietlyLogOut() {
        try {
            facade.logout(session.authToken());
        } catch (ResponseException ignored) {
            // nothing useful to tell the user while quitting
        }
        endSession();
    }

    private void createGame(String[] words) {
        if (words.length < 2) {
            ErrorPrinter.print("Usage: create <NAME>");
            return;
        }

        // allow names with spaces, e.g. "create my cool game"
        String gameName = String.join(" ", Arrays.copyOfRange(words, 1, words.length));
        try {
            facade.createGame(session.authToken(), new CreateGameRequest(gameName));
            System.out.println("Created game \"" + gameName + "\". Use list to see it.");
        } catch (ResponseException e) {
            handleServerError(e);
        }
    }

    private void listGames() {
        try {
            ListGamesResult result = facade.listGames(session.authToken());
            lastListedGames = new ArrayList<>(result.games());
        } catch (ResponseException e) {
            handleServerError(e);
            return;
        }

        if (lastListedGames.isEmpty()) {
            System.out.println("No games yet. Use create <NAME> to make one.");
            return;
        }
        printGameList();
    }

    private void printGameList() {
        // pad names so the WHITE/BLACK columns line up
        int nameWidth = 0;
        for (GameData game : lastListedGames) {
            nameWidth = Math.max(nameWidth, game.gameName().length());
        }

        for (int i = 0; i < lastListedGames.size(); i++) {
            GameData game = lastListedGames.get(i);
            String number = String.format("%3d. ", i + 1);
            String name = String.format("%-" + nameWidth + "s", game.gameName());
            System.out.println(number + name
                    + "   WHITE: " + String.format("%-12s", playerName(game.whiteUsername()))
                    + " BLACK: " + playerName(game.blackUsername()));
        }
    }

    private void playGame(String[] words) {
        if (words.length != 3) {
            ErrorPrinter.print("Usage: play <NUMBER> <WHITE|BLACK>");
            return;
        }

        GameData game = findListedGame(words[1]);
        if (game == null) {
            return; // findListedGame already printed the problem
        }

        ChessGame.TeamColor color = InputParser.parseColor(words[2]);
        if (color == null) {
            ErrorPrinter.print("Color must be WHITE or BLACK.");
            return;
        }

        // already sitting in that seat? just show the board again
        String currentPlayer;
        if (color == ChessGame.TeamColor.WHITE) {
            currentPlayer = game.whiteUsername();
        } else {
            currentPlayer = game.blackUsername();
        }
        if (session.username().equals(currentPlayer)) {
            System.out.println("Rejoining \"" + game.gameName() + "\" as " + color + ".");
            gameplay.enterGame(game, color);
            return;
        }

        try {
            facade.joinGame(session.authToken(), new JoinGameRequest(color, game.gameID()));
            System.out.println("Joined \"" + game.gameName() + "\" as " + color + ".");
            rememberSeat(game, color);
            gameplay.enterGame(game, color);
        } catch (ResponseException e) {
            if (e.getStatusCode() == 403) {
                ErrorPrinter.print("That color is already taken in this game.");
            } else if (e.getStatusCode() == 400) {
                ErrorPrinter.print("That game no longer exists. Run list to refresh.");
            } else {
                handleServerError(e);
            }
        }
    }

    private void observeGame(String[] words) {
        if (words.length != 2) {
            ErrorPrinter.print("Usage: observe <NUMBER>");
            return;
        }

        GameData game = findListedGame(words[1]);
        if (game == null) {
            return;
        }

        System.out.println("Observing \"" + game.gameName() + "\".");
        gameplay.enterGame(game, null);
    }

    // Turns the number the user typed into a game from the last list.
    // Prints a message and returns null if it can't.
    private GameData findListedGame(String numberText) {
        if (lastListedGames == null) {
            ErrorPrinter.print("Run list first to see game numbers.");
            return null;
        }

        int number;
        try {
            number = Integer.parseInt(numberText);
        } catch (NumberFormatException e) {
            ErrorPrinter.print("\"" + numberText + "\" is not a game number.");
            return null;
        }

        if (number < 1 || number > lastListedGames.size()) {
            ErrorPrinter.print("No game with that number. Run list to see the games.");
            return null;
        }
        return lastListedGames.get(number - 1);
    }

    // Update our saved list so it shows we're now in that seat
    private void rememberSeat(GameData game, ChessGame.TeamColor color) {
        GameData updated;
        if (color == ChessGame.TeamColor.WHITE) {
            updated = new GameData(game.gameID(), session.username(), game.blackUsername(), game.gameName(), game.game());
        } else {
            updated = new GameData(game.gameID(), game.whiteUsername(), session.username(), game.gameName(), game.game());
        }
        int index = lastListedGames.indexOf(game);
        lastListedGames.set(index, updated);
    }

    private String playerName(String name) {
        return name == null ? "(open)" : name;
    }

    // For errors while logged in. A 401 means our session is gone
    // (e.g. the server restarted), so drop back to the logged-out menu.
    private void handleServerError(ResponseException e) {
        if (e.getStatusCode() == 401) {
            endSession();
            ErrorPrinter.print("Your session has expired. Please log in again.");
        } else {
            ErrorPrinter.printFriendly(e);
        }
    }

    private void endSession() {
        session.clear();
        lastListedGames = null;
    }
}
