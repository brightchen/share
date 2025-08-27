package bc.studio.og;

import javax.websocket.*;

import org.springframework.web.socket.CloseStatus;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;

@ClientEndpoint
public class TestClientEndpoint {

    Session session;
    CountDownLatch latch;
    private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>();

    public TestClientEndpoint(CountDownLatch latch) {
        this.latch = latch;
    }

    @OnOpen
    public void onOpen(Session session) {
        this.session = session;
        System.out.println("Client connected: " + session.getId());
    }

    @OnMessage
    public void onMessage(String message) {
        messages.add(message);
        latch.countDown();
    }

    @OnClose
    // public void onClose(Session session, CloseStatus closeStatus) {
    //     System.out.println("Client disconnected: " + closeStatus);
    // }
    public void onClose(Session session) {
        System.out.println("Client disconnected: " + session);
    }

    @OnError
    public void onError(Session session, Throwable throwable) {
        throwable.printStackTrace();
    }

    public void sendMessage(String message) throws IOException {
        session.getBasicRemote().sendText(message);
    }

    public String getNextMessage() throws InterruptedException {
        return messages.take();
    }
}

