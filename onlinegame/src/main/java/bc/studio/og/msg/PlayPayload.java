package bc.studio.og.msg;

public record PlayPayload(String gameSessionId, String playerId, int x,int y) {
}

