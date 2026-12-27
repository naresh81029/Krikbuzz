package live.krikbuzz;

import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionalEventListener;

@Configuration
@ConditionalOnProperty(name = "app.redis-enabled", havingValue = "true")
class RedisRelay {
    private static final Logger LOG = LoggerFactory.getLogger(RedisRelay.class);
    private static final String CHANNEL = "krikbuzz:demo:live";
    private final String instance = UUID.randomUUID().toString();
    private final LiveSocket sockets;
    private final ObjectMapper json;
    private final StringRedisTemplate redis;

    record Envelope(String source, JsonNode event) {}

    RedisRelay(LiveSocket sockets, ObjectMapper json, StringRedisTemplate redis) {
        this.sockets = sockets;
        this.json = json;
        this.redis = redis;
    }

    @Bean
    RedisMessageListenerContainer liveSubscriber(RedisConnectionFactory factory) {
        var listener = new RedisMessageListenerContainer();
        listener.setConnectionFactory(factory);
        listener.addMessageListener((message, pattern) -> receive(message.getBody()), new ChannelTopic(CHANNEL));
        return listener;
    }

    @Async("relayExecutor")
    @TransactionalEventListener
    public void delivery(MatchService.Delivered delivery) {
        publish(delivery.ball());
    }

    @Async("relayExecutor")
    @EventListener
    public void chat(ChatMessage.View chat) { publish(chat); }

    @Async("relayExecutor")
    @EventListener
    public void commentary(Commentary.View commentary) { publish(commentary); }

    @Async("relayExecutor")
    @EventListener
    public void summary(InningsSummary.View summary) { publish(summary); }

    private void publish(Object event) {
        try {
            redis.convertAndSend(CHANNEL, json.writeValueAsString(new Envelope(instance, json.valueToTree(event))));
        } catch (Exception e) {
            LOG.warn("Redis fan-out unavailable for {}: {}", event.getClass().getSimpleName(), e.getClass().getSimpleName());
        }
    }

    private void receive(byte[] bytes) {
        try {
            Envelope message = json.readValue(bytes, Envelope.class);
            if (instance.equals(message.source())) return;
            // A ball is only a wake-up signal. The ordered database log determines what to send.
            if (message.event().path("type").asText().equals("ball")) sockets.dispatch();
            else sockets.broadcast(message.event());
        } catch (Exception e) {
            LOG.warn("Could not process Redis fan-out: {}", e.getClass().getSimpleName());
        }
    }
}
