package ui;

import client.ServerFacade;

import java.util.Scanner;

public class Repl {

    private final Scanner scanner = new Scanner(System.in);
    private final ClientSession session = new ClientSession();
    private final PreloginClient prelogin;
    private final PostloginClient postlogin;
    private final GameplayClient gameplay;

    public Repl(ServerFacade facade, int port) {
        prelogin = new PreloginClient(facade, session);
        gameplay = new GameplayClient(port, session, scanner);
        postlogin = new PostloginClient(facade, session, gameplay);
    }

    public void run() {
        System.out.println("♕ Welcome to 240 Chess. Type help to get started.");

        boolean running = true;
        while (running) {
            Client client = currentClient();
            client.printPrompt();
            if (!scanner.hasNextLine()) {
                break; // input was closed (e.g. Ctrl+D)
            }
            String[] words = scanner.nextLine().trim().split("\\s+");
            if (words[0].isEmpty()) {
                continue;
            }

            try {
                running = client.handle(words);
            } catch (Exception e) {
                ErrorPrinter.print("Something went wrong. Please try again.");
            }
        }

        System.out.println("Goodbye!");
    }

    private Client currentClient() {
        if (!session.isLoggedIn()) {
            return prelogin;
        }
        if (gameplay.isInGame()) {
            return gameplay;
        }
        return postlogin;
    }
}
