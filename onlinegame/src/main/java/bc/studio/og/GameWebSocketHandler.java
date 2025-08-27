package bc.studio.og;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import bc.studio.og.msg.*;

@Component
public class GameWebSocketHandler extends TextWebSocketHandler {
    private static final org.slf4j.Logger logger = 
            LoggerFactory.getLogger(GameWebSocketHandler.class);    
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ConcurrentHashMap<String, GameSession> games = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> playerToGame = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        System.out.println("New WebSocket connection: " + session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        WebSocketMessage wsMessage = objectMapper.readValue(message.getPayload(), WebSocketMessage.class);

        switch (wsMessage.type()) {
            case createGame:
                handleCreateGame(session, wsMessage);
                break;
            case joinGame:
                handleJoinGame(session, wsMessage);
                break;
            case play:
                handlePlay(session, wsMessage);
                break;
            default:
                System.out.println("Unknown message type: " + wsMessage.type());
        }
    }

    private void handleCreateGame(WebSocketSession session, WebSocketMessage wsMessage) throws IOException {
        CreateGamePayload payload = objectMapper.convertValue(wsMessage.payload(), CreateGamePayload.class);
        GameSession game = new GameSession();
        game.addPlayer(payload.playerId(), session);
        games.put(game.getGameSessionId(), game);
        playerToGame.put(payload.playerId(), game.getGameSessionId());

        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(
            new WebSocketMessage(MsgType.gameCreated, game)
        )));
    }

    private void handleJoinGame(WebSocketSession session, WebSocketMessage wsMessage) throws IOException {
        JoinGamePayload payload = objectMapper.convertValue(wsMessage.payload(), JoinGamePayload.class);
        GameSession game = games.get(payload.gameSessionId());

        if (game != null && game.getPlayer2Id() == null) {
            game.addPlayer(payload.playerId(), session);
            playerToGame.put(payload.playerId(), game.getGameSessionId());
            game.setTurn(game.getPlayer1Id()); // Player 1 starts
            broadcast(game, new WebSocketMessage(MsgType.gameStarted, game));
        } else {
            session.sendMessage(new TextMessage("{\"error\": \"Game not found or full\"}"));
        }
    }

    private void handlePlay(WebSocketSession session, WebSocketMessage wsMessage) throws IOException {
        PlayPayload payload = objectMapper.convertValue(wsMessage.payload(), PlayPayload.class);
        GameSession game = games.get(payload.gameSessionId());

        if (game != null && game.getTurn().equals(payload.playerId())) {
            int x = payload.x();
            int y = payload.y();
            char symbol = game.getTurn().equals(game.getPlayer1Id()) ? 'X' : 'O';

            if (x >= 0 && x < 3 && y >= 0 && y < 3 && game.getBoard()[x][y] == ' ') {
                game.getBoard()[x][y] = symbol;
                boolean win = isWin(game.getBoard(), x, y);
                log("played. winning: " + win);
                if(win) {
                    game.setWinner(game.getTurn());
                    broadcast(game, new WebSocketMessage(MsgType.gameDone, game));
                    log("broadcasted.");
                } else {
                    game.setTurn(game.getTurn().equals(game.getPlayer1Id()) ? game.getPlayer2Id() : game.getPlayer1Id());
                    broadcast(game, new WebSocketMessage(MsgType.gameContinue, game));
                }
            } else {
                session.sendMessage(new TextMessage("{\"error\": \"Invalid move\"}"));
            }
        } else {
            session.sendMessage(new TextMessage("{\"error\": \"Not your turn or game not found\"}"));
        }
    }

    private static void log(String msg) {
        logger.info(msg);
    }
    
    private static boolean isWin(char[][] bd, int x, int y) {
        return bd[x][0] == bd[x][1] && bd[x][1] == bd[x][2] 
            || bd[0][y] == bd[1][y] && bd[1][y] == bd[2][y] 
            || bd[0][0] == bd[1][1] && bd[1][1] == bd[2][2] 
            || bd[0][2] == bd[1][1] && bd[1][1] == bd[2][0]; 
    }

    private void broadcast(GameSession game, WebSocketMessage wsMessage) throws IOException {
        String jsonMessage = objectMapper.writeValueAsString(wsMessage);
        for (WebSocketSession session : game.getPlayers().values()) {
            session.sendMessage(new TextMessage(jsonMessage));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        System.out.println("WebSocket connection closed: " + session.getId());
        // Clean up logic, e.g., remove player from game
        String playerId = session.getId(); // Note: A more robust user ID mapping is needed here
        String gameId = playerToGame.remove(playerId);
        if (gameId != null) {
            GameSession game = games.get(gameId);
            if (game != null) {
                game.getPlayers().remove(playerId);
                if (game.getPlayers().isEmpty()) {
                    games.remove(gameId);
                } else {
                    // Notify other player that opponent disconnected
                    broadcast(game, new WebSocketMessage(MsgType.playerDisconnected, playerId));
                }
            }
        }
    }
}

