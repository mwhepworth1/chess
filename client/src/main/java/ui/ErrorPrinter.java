package ui;

import client.ResponseException;

import static ui.EscapeSequences.RESET_TEXT_COLOR;
import static ui.EscapeSequences.SET_TEXT_COLOR_RED;

public final class ErrorPrinter {

    private ErrorPrinter() {
    }

    public static void print(String message) {
        System.out.println(SET_TEXT_COLOR_RED + message + RESET_TEXT_COLOR);
    }

    public static void printFriendly(ResponseException e) {
        print(friendlyMessage(e));
    }

    // General messages for errors that aren't specific to one command
    public static String friendlyMessage(ResponseException e) {
        return switch (e.getStatusCode()) {
            case 0 -> "Can't reach the server. Is it running?";
            case 400 -> "Missing or invalid information.";
            case 401 -> "You need to log in again.";
            case 403 -> "That's already taken.";
            default -> "Something went wrong. Please try again.";
        };
    }
}
