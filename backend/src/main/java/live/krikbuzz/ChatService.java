package live.krikbuzz;

import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class ChatService {
    private final ChatMessages messages;
    private final ChatRateLimit rateLimit;
    private final MatchAi ai;
    private final ApplicationEventPublisher events;

    ChatService(ChatMessages messages, ChatRateLimit rateLimit, MatchAi ai, ApplicationEventPublisher events) {
        this.messages = messages;
        this.rateLimit = rateLimit;
        this.ai = ai;
        this.events = events;
    }

    ChatMessage.View post(String id, String email, String text) {
        MatchService.validateMatch(id);
        String name = rateLimit.reserve(email);
        if (!ai.approved(text)) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Message blocked by moderation");
        var view = messages.save(new ChatMessage(name, text.strip(), Instant.now())).view();
        events.publishEvent(view);
        return view;
    }

    List<ChatMessage.View> recent(String id) {
        MatchService.validateMatch(id);
        var result = new ArrayList<>(messages.findTop50ByOrderByIdDesc().stream().map(ChatMessage::view).toList());
        Collections.reverse(result);
        return result;
    }

}
