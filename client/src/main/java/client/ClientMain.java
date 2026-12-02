package client;

import ui.Repl;

public class ClientMain {
    public static void main(String[] args) {
        int port = 8080;
        ServerFacade facade = new ServerFacade(port);
        Repl repl = new Repl(facade, port);
        repl.run();
    }
}
