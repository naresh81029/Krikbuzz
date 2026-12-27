package live.krikbuzz;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches/demo/push")
class PushApi {
    record Keys(@NotBlank @Size(max = 100) String p256dh, @NotBlank @Size(max = 32) String auth) {}
    record Subscription(@NotBlank @Size(max = 1800) String endpoint, @NotNull @Valid Keys keys) {}
    private final WicketPush push;
    private final WicketSubscriptions subscriptions;

    PushApi(WicketPush push, WicketSubscriptions subscriptions) {
        this.push = push;
        this.subscriptions = subscriptions;
    }

    @GetMapping
    Map<String, String> config() { return Map.of("publicKey", push.publicKey()); }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void add(@Valid @RequestBody Subscription body) {
        push.subscribe(body.endpoint(), body.keys().p256dh(), body.keys().auth());
    }

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void test(@Valid @RequestBody Subscription body) {
        push.test(body.endpoint(), body.keys().p256dh(), body.keys().auth());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@Valid @RequestBody Subscription body) {
        subscriptions.findById(body.endpoint()).filter(row -> row.authSecret.equals(body.keys().auth()))
            .ifPresent(subscriptions::delete);
    }
}
