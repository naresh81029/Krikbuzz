package live.krikbuzz;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
class WebSocketConfig implements WebSocketConfigurer {
    private final LiveSocket socket;

    WebSocketConfig(LiveSocket socket) { this.socket = socket; }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(socket, "/ws");
    }

    @Bean("commentaryExecutor")
    static Executor commentaryExecutor() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(4);
        pool.setMaxPoolSize(8);
        pool.setQueueCapacity(500);
        pool.setThreadNamePrefix("commentary-");
        pool.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        return pool;
    }

    @Bean("socketExecutor")
    static Executor socketExecutor() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(12);
        pool.setMaxPoolSize(32);
        pool.setQueueCapacity(200);
        pool.setThreadNamePrefix("live-socket-");
        return pool;
    }

    @Bean("relayExecutor")
    static Executor relayExecutor() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(2);
        pool.setMaxPoolSize(4);
        pool.setQueueCapacity(100);
        pool.setThreadNamePrefix("redis-relay-");
        pool.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        return pool;
    }

    @Bean("pushExecutor")
    static Executor pushExecutor() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(2);
        pool.setQueueCapacity(50);
        pool.setThreadNamePrefix("wicket-push-");
        pool.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        return pool;
    }
}
