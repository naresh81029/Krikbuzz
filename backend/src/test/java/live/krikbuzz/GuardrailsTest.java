package live.krikbuzz;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class GuardrailsTest {
    @Test void subscriptionsAreRestrictedToBrowserPushServices() {
        assertThat(WicketPush.trusted("https://fcm.googleapis.com/fcm/send/test")).isTrue();
        assertThat(WicketPush.trusted("https://wns2-par02p.notify.windows.com/w/test")).isTrue();
        assertThat(WicketPush.trusted("https://fcm.googleapis.com.example.org/test")).isFalse();
        assertThat(WicketPush.trusted("http://localhost:8080/api/health")).isFalse();
        assertThat(WicketPush.trusted("https://example.com@fcm.googleapis.com/test")).isFalse();
    }
}
