package ui;

public interface Client {

    String prompt();

    boolean handle(String[] words);

    default void printPrompt() {
        System.out.print("\n" + prompt() + " >>> ");
    }
}
