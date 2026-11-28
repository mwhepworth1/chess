package server.websocket;

import com.google.gson.Gson;
import org.eclipse.jetty.websocket.api.Session;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionManager {

    private final Map<Integer, Set<Session>> gameSessions = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public void add(int gameID, Session session) {
        gameSessions.computeIfAbsent(gameID, id -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void remove(int gameID, Session session) {
        Set<Session> sessions = gameSessions.get(gameID);
        if (sessions != null) {
            sessions.remove(session);
        }
    }

    public void remove(Session session) {
        for (Set<Session> sessions : gameSessions.values()) {
            sessions.remove(session);
        }
    }

    public void send(Session session, ServerMessage message) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.getRemote().sendString(gson.toJson(message));
        } catch (IOException e) {
            remove(session);
        }
    }

    public void broadcast(int gameID, ServerMessage message, Session exclude) {
        Set<Session> sessions = gameSessions.get(gameID);
        if (sessions == null) {
            return;
        }
        String json = gson.toJson(message);
        for (Session session : sessions) {
            if (!session.isOpen()) {
                sessions.remove(session);
            } else if (!session.equals(exclude)) {
                try {
                    session.getRemote().sendString(json);
                } catch (IOException e) {
                    sessions.remove(session);
                }
            }
        }
    }
}
