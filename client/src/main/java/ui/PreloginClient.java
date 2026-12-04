package ui;

import client.ResponseException;
import client.ServerFacade;
import model.LoginRequest;
import model.LoginResult;
import model.RegisterRequest;
import model.RegisterResult;

public class PreloginClient implements Client {

    private final ServerFacade facade;
    private final ClientSession session;

    public PreloginClient(ServerFacade facade, ClientSession session) {
        this.facade = facade;
        this.session = session;
    }

    @Override
    public String prompt() {
        return "[LOGGED_OUT]";
    }

    @Override
    public boolean handle(String[] words) {
        switch (words[0].toLowerCase()) {
            case "help" -> printHelp();
            case "quit" -> {
                return false;
            }
            case "register" -> register(words);
            case "login" -> login(words);
            case "logout", "create", "list", "play", "observe" -> ErrorPrinter.print("Please log in first.");
            default -> ErrorPrinter.print("Unknown command. Type help to see what you can do.");
        }
        return true;
    }

    private void printHelp() {
        System.out.println("  register <USERNAME> <PASSWORD> <EMAIL> - create an account");
        System.out.println("  login <USERNAME> <PASSWORD> - log in to play chess");
        System.out.println("  quit - exit the program");
        System.out.println("  help - show this list");
    }

    private void register(String[] words) {
        if (words.length != 4) {
            ErrorPrinter.print("Usage: register <USERNAME> <PASSWORD> <EMAIL>");
            return;
        }

        try {
            RegisterResult result = facade.register(new RegisterRequest(words[1], words[2], words[3]));
            session.logIn(result.authToken(), result.username());
            System.out.println("Registered and logged in as " + result.username() + ".");
        } catch (ResponseException e) {
            if (e.getStatusCode() == 403) {
                ErrorPrinter.print("That username is already taken.");
            } else {
                ErrorPrinter.printFriendly(e);
            }
        }
    }

    private void login(String[] words) {
        if (words.length != 3) {
            ErrorPrinter.print("Usage: login <USERNAME> <PASSWORD>");
            return;
        }

        try {
            LoginResult result = facade.login(new LoginRequest(words[1], words[2]));
            session.logIn(result.authToken(), result.username());
            System.out.println("Logged in as " + result.username() + ".");
        } catch (ResponseException e) {
            if (e.getStatusCode() == 401) {
                ErrorPrinter.print("Incorrect username or password.");
            } else {
                ErrorPrinter.printFriendly(e);
            }
        }
    }
}
