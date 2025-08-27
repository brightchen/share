package bc.studio.og;

import lombok.Data;
import java.util.concurrent.ConcurrentHashMap;
import java.util.UUID;
import org.springframework.web.socket.WebSocketSession;

import com.fasterxml.jackson.annotation.JsonIgnore;

@Data
public class GameSession {
    private static final int SIDE_SIZE = 3;
    private String gameSessionId;
    private String player1Id;
    private String player2Id;
    private char[][] board = new char[SIDE_SIZE][SIDE_SIZE];
    private String turn;  //who going to play
    private String winner;

    @JsonIgnore
    private ConcurrentHashMap<String, WebSocketSession> players = new ConcurrentHashMap<>();

    public GameSession() {
        this.gameSessionId = UUID.randomUUID().toString();
        // Initialize an empty board
        for (int i = 0; i < SIDE_SIZE; i++) {
            for (int j = 0; j < SIDE_SIZE; j++) {
                this.board[i][j] = ' ';
            }
        }
    }

    public void addPlayer(String playerId, WebSocketSession session) {
        if (player1Id == null) {
            this.player1Id = playerId;
        } else if (player2Id == null) {
            this.player2Id = playerId;
        }
        this.players.put(playerId, session);
    }
}
