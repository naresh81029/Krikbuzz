package live.krikbuzz;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

@Component
class LiveSocket extends TextWebSocketHandler {
    private final MatchService matches;
    private final ObjectMapper json;
    private final Executor writers;
    private final Map<String, Peer> peers = new ConcurrentHashMap<>();

    private static class Peer {
        final WebSocketSession session;
        final Queue<Object> sideEvents = new ArrayBlockingQueue<>(100);
        final AtomicBoolean writing = new AtomicBoolean();
        volatile long since;

        Peer(WebSocketSession session, long since) {
            this.session = session;
            this.since = since;
        }
    }

    LiveSocket(MatchService matches, ObjectMapper json, @Qualifier("socketExecutor") Executor writers) {
        this.matches = matches;
        this.json = json;
        this.writers = writers;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        var parameters = UriComponentsBuilder.fromUri(Objects.requireNonNull(session.getUri()))
            .build().getQueryParams();
        try {
            MatchService.validateMatch(parameters.getFirst("matchId"));
            String cursor = parameters.getFirst("since");
            long since = cursor == null ? 0 : Long.parseLong(cursor);
            if (since < 0) throw new IllegalArgumentException("Negative sequence");
            peers.put(session.getId(), new Peer(session, since));
        } catch (RuntimeException e) {
            session.close(CloseStatus.POLICY_VIOLATION);
        }
    }

    @Scheduled(fixedDelay = 100)
    void dispatch() {
        Map<Long, List<Ball.BallView>> batches = new HashMap<>();
        for (Peer peer : peers.values()) {
            if (!peer.writing.compareAndSet(false, true)) continue;
            boolean submitted = false;
            try {
                var batch = batches.computeIfAbsent(peer.since, matches::batch);
                if (!batch.isEmpty() || !peer.sideEvents.isEmpty()) {
                    writers.execute(() -> send(peer, batch));
                    submitted = true;
                }
            } catch (RejectedExecutionException e) {
                // Leave the cursor in place and try again on the next tick.
            } finally {
                if (!submitted) peer.writing.set(false);
            }
        }
    }

    private void send(Peer peer, List<Ball.BallView> batch) {
        try {
            for (var ball : batch) {
                write(peer, ball);
                peer.since = ball.seq();
            }
            for (int count = 0; count < 100; count++) {
                Object event = peer.sideEvents.poll();
                if (event == null) break;
                write(peer, event);
            }
        } catch (IOException | IllegalStateException e) {
            peers.remove(peer.session.getId());
            try { peer.session.close(CloseStatus.SERVER_ERROR); }
            catch (IOException ignored) { /* Connection already lost. */ }
        } finally {
            peer.writing.set(false);
        }
    }

    private void write(Peer peer, Object event) throws IOException {
        peer.session.sendMessage(new TextMessage(json.writeValueAsString(event)));
    }

    @EventListener
    void chat(ChatMessage.View chat) { broadcast(chat); }

    @EventListener
    void commentary(Commentary.View commentary) { broadcast(commentary); }

    @EventListener
    void summary(InningsSummary.View summary) { broadcast(summary); }

    void broadcast(Object event) {
        for (Peer peer : peers.values()) {
            if (!peer.sideEvents.offer(event)) {
                peer.sideEvents.poll();
                peer.sideEvents.offer(event);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        peers.remove(session.getId());
    }
}
