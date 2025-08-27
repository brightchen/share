package bc.studio.og;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import javax.websocket.ContainerProvider;
import javax.websocket.WebSocketContainer;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import bc.studio.og.msg.*;


@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class GameIntegrationTest {

    @LocalServerPort
    private Integer port;

    private WebSocketContainer container;
    private ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    public void setup() {
        this.container = ContainerProvider.getWebSocketContainer();
    }

    @Test
    public void testTwoPlayersGameFlow() throws Exception {
        // Unique player IDs for the test
        String player1Id = "test-player-1-" + UUID.randomUUID();
        String player2Id = "test-player-2-" + UUID.randomUUID();

        // Use latches to wait for expected server responses
        CountDownLatch createGameLatch = new CountDownLatch(1);
        TestClientEndpoint c1 = new TestClientEndpoint(createGameLatch);
        container.connectToServer(c1, new URI("ws://localhost:" + port + "/game"));

        // Step 1: Player 1 creates a game
        c1.sendMessage(objectMapper.writeValueAsString(new WebSocketMessage(MsgType.createGame, new CreateGamePayload(player1Id))));
        createGameLatch.await(5, TimeUnit.SECONDS);

        WebSocketMessage response1 = objectMapper.readValue(c1.getNextMessage(), WebSocketMessage.class);
        log("createGame response: " + response1.type());
        assertEquals(MsgType.gameCreated, response1.type());
        String gameSessionId = objectMapper.convertValue(response1.payload(), GameSession.class).getGameSessionId();

        // Step 2: Player 2 joins the game
        CountDownLatch joinGameLatch = new CountDownLatch(2);
        TestClientEndpoint c2 = new TestClientEndpoint(joinGameLatch);
        container.connectToServer(c2, new URI("ws://localhost:" + port + "/game"));

        c2.sendMessage(objectMapper.writeValueAsString(new WebSocketMessage(MsgType.joinGame, new JoinGamePayload(gameSessionId, player2Id))));
        joinGameLatch.await(5, TimeUnit.SECONDS);

        // Verify both players receive the gameStarted message
        WebSocketMessage response2p1 = objectMapper.readValue(c1.getNextMessage(), WebSocketMessage.class);
        WebSocketMessage response2p2 = objectMapper.readValue(c2.getNextMessage(), 
                WebSocketMessage.class);
        log("responses: player1: " + response2p1.type() + "; player2: " + response2p2.type());
        assertEquals(MsgType.gameStarted, response2p1.type());
        assertEquals(MsgType.gameStarted, response2p2.type());

        // Player 1 play(1,1)
        playAndVerify(c1, c2, gameSessionId, player1Id, player2Id, 
                player1Id, 1, 1, MsgType.gameContinue, "player1(1,1)");
        //player2: 0,1
        playAndVerify(c1, c2, gameSessionId, player1Id, player2Id, 
                player2Id, 0, 1, MsgType.gameContinue, "player2(0,1)");
        //player1: 0,0
        playAndVerify(c1, c2, gameSessionId, player1Id, player2Id, 
                player1Id, 0, 0, MsgType.gameContinue, "player1(0,0)");
        //player2: 2,0
        playAndVerify(c1, c2, gameSessionId, player1Id, player2Id, 
                player2Id, 2, 0, MsgType.gameContinue, "player2(2,0)");
        //player1: 2,2
        playAndVerify(c1, c2, gameSessionId, player1Id, player2Id, 
                player1Id, 2, 2, MsgType.gameDone, "player1(2,2)");
        // Clean up
        c1.session.close();
        c2.session.close();
    }

    private void playAndVerify(TestClientEndpoint c1, TestClientEndpoint c2, String gameSessionId,
            String player1Id, String player2Id, String player, int x, int y,
            MsgType type, String hint) 
                throws JsonProcessingException, IOException, InterruptedException {
            CountDownLatch moveLatch = new CountDownLatch(2);
            c1.latch = moveLatch; // Reuse the latch
            c2.latch = moveLatch;

            TestClientEndpoint client = player.equals(player1Id) ? c1 : c2;
            client.sendMessage(objectMapper.writeValueAsString(new WebSocketMessage(MsgType.play, new PlayPayload(gameSessionId, player, x, y))));
            log(hint + ": send message to server");
            moveLatch.await(2, TimeUnit.SECONDS);

            // Verify both players receive the gameStateUpdate message
            WebSocketMessage rsp1 = objectMapper.readValue(c1.getNextMessage(), WebSocketMessage.class);
            log(hint + ": received response from client1");
            WebSocketMessage rsp2 = objectMapper.readValue(c2.getNextMessage(), WebSocketMessage.class);
            log(hint + ": received response from client2");
            log(hint + ": responses: player1: " + rsp1.type() + "; player2: " + rsp2.type());
            assertEquals(type, rsp1.type());
            assertEquals(type, rsp2.type());

            GameSession updatedGame = objectMapper.convertValue(rsp1.payload(), 
                    GameSession.class);
            assertEquals(player.equals(player1Id) ? 'X' : 'O', 
                    updatedGame.getBoard()[x][y]);
            if(MsgType.gameDone != type) {
                assertEquals(player.equals(player1Id) ? player2Id : player1Id, 
                        updatedGame.getTurn());
            }

            log(hint + ": verified. ");
    }

    private static void log(String info) {
        System.out.println("======== " + info);
    }
}
