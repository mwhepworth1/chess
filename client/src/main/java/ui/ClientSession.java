package ui;

public class ClientSession {

    // authToken is null when logged out
    private String authToken;
    private String username;

    public void logIn(String authToken, String username) {
        this.authToken = authToken;
        this.username = username;
    }

    public void clear() {
        authToken = null;
        username = null;
    }

    public boolean isLoggedIn() {
        return authToken != null;
    }

    public String authToken() {
        return authToken;
    }

    public String username() {
        return username;
    }
}
