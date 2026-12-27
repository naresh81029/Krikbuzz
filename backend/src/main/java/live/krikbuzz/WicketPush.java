package live.krikbuzz;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.Base64;
import java.util.Set;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

@Service
class WicketPush {
    private static final Set<String> PROVIDERS = Set.of("fcm.googleapis.com", "updates.push.services.mozilla.com",
        "web.push.apple.com", "notify.windows.com");
    private final WicketSubscriptions subscriptions;
    private final ObjectMapper json;
    private final PushService signer;
    private final String publicKey;
    private final CloseableHttpClient client = HttpClients.custom().disableRedirectHandling()
        .setDefaultRequestConfig(RequestConfig.custom().setConnectTimeout(3000)
            .setSocketTimeout(4000).setConnectionRequestTimeout(3000).build()).build();

    WicketPush(WicketSubscriptions subscriptions, ObjectMapper json,
               @Value("${VAPID_PUBLIC_KEY:}") String publicKey,
               @Value("${VAPID_PRIVATE_KEY:}") String privateKey,
               @Value("${VAPID_SUBJECT:mailto:admin@example.test}") String contact)
            throws GeneralSecurityException {
        this.subscriptions = subscriptions;
        this.json = json;
        this.publicKey = publicKey;
        if (publicKey.isBlank() != privateKey.isBlank()) {
            throw new IllegalArgumentException("Set both VAPID keys");
        }
        if (publicKey.isBlank()) {
            signer = null;
        } else {
            Security.addProvider(new BouncyCastleProvider());
            signer = new PushService(publicKey, privateKey, contact);
        }
    }

    String publicKey() { return publicKey; }

    static boolean trusted(String endpoint) {
        URI uri = URI.create(endpoint);
        String host = uri.getHost();
        return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
            && uri.getPort() == -1 && uri.getFragment() == null && uri.getPath().length() > 1
            && (PROVIDERS.contains(host) || host.endsWith(".notify.windows.com")
                || host.endsWith(".push.apple.com"));
    }

    void subscribe(String endpoint, String key, String auth) {
        if (signer == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        try {
            if (!trusted(endpoint) || Base64.getUrlDecoder().decode(key).length != 65
                    || Base64.getUrlDecoder().decode(auth).length != 16) {
                throw new IllegalArgumentException();
            }
            var probe = new Notification(endpoint, key, auth, new byte[] { 1 });
            // Validate encryption and signing locally before accepting a browser subscription.
            signer.preparePost(probe, Encoding.AES128GCM);
        } catch (GeneralSecurityException | IllegalArgumentException | java.io.IOException | org.jose4j.lang.JoseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid browser subscription");
        }
        subscriptions.save(new WicketSubscription(endpoint, key, auth));
    }

    @Async("pushExecutor")
    @TransactionalEventListener
    public void deliver(MatchService.Delivered delivered) {
        var ball = delivered.ball();
        if (signer == null || !ball.wicket()) return;
        for (var subscriber : subscriptions.findAll()) {
            send(subscriber, ball);
        }
    }

    void test(String endpoint, String key, String auth) {
        if (signer == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        var subscriber = subscriptions.findById(endpoint)
            .filter(row -> row.authSecret.equals(auth) && row.publicKey.equals(key))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        synchronized (lastTest) {
            long now = System.currentTimeMillis();
            lastTest.values().removeIf(time -> now - time >= 15000);
            if (lastTest.putIfAbsent(endpoint, now) != null) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            }
        }
        if (!send(subscriber, java.util.Map.of("type", "wicket-test"))) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    private final java.util.Map<String, Long> lastTest = new java.util.HashMap<>();

    private boolean send(WicketSubscription subscriber, Object payload) {
        try {
            var message = new Notification(subscriber.endpoint, subscriber.publicKey, subscriber.authSecret,
                json.writeValueAsBytes(payload), 60);
            var request = signer.preparePost(message, Encoding.AES128GCM);
            try (var response = client.execute(request)) {
                int status = response.getStatusLine().getStatusCode();
                if (status >= 200 && status < 300) return true;
                if (status == 404 || status == 410) subscriptions.delete(subscriber);
                else if (status >= 400) LoggerFactory.getLogger(getClass()).warn("Push returned HTTP {}", status);
            }
        } catch (Exception e) {
            LoggerFactory.getLogger(getClass()).warn("Wicket delivery failed: {}", e.getClass().getSimpleName());
        }
        return false;
    }

    @PreDestroy
    void close() throws java.io.IOException { client.close(); }
}
