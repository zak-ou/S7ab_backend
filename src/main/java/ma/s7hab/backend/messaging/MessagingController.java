package ma.s7hab.backend.messaging;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import ma.s7hab.backend.common.util.ApiPaths;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MessagingController {

    private final MessagingService messaging;

    MessagingController(MessagingService messaging) {
        this.messaging = messaging;
    }

    @PostMapping(ApiPaths.CONVERSATIONS)
    ResponseEntity<MessagingDtos.ConversationResponse> start(@AuthenticationPrincipal Jwt principal,
                                                             @Valid @RequestBody MessagingDtos.StartConversation request) {
        var result = messaging.start(principal, request);
        var response = result.created()
                ? ResponseEntity.created(URI.create(ApiPaths.CONVERSATIONS + "/" + result.conversation().id()))
                : ResponseEntity.ok();
        return response.cacheControl(CacheControl.noStore()).body(result.conversation());
    }

    @GetMapping(ApiPaths.CONVERSATIONS)
    ResponseEntity<MessagingDtos.PageResult<MessagingDtos.ConversationResponse>> inbox(
            @AuthenticationPrincipal Jwt principal, @Valid @ModelAttribute MessagingDtos.PageQuery query) {
        return noStore(messaging.inbox(principal, query));
    }

    @GetMapping(ApiPaths.CONVERSATION)
    ResponseEntity<MessagingDtos.ConversationResponse> conversation(@AuthenticationPrincipal Jwt principal,
                                                                    @PathVariable UUID id) {
        return noStore(messaging.conversation(principal, id));
    }

    @GetMapping(ApiPaths.CONVERSATION_MESSAGES)
    ResponseEntity<MessagingDtos.PageResult<MessagingDtos.MessageResponse>> history(
            @AuthenticationPrincipal Jwt principal, @PathVariable UUID id, @Valid @ModelAttribute MessagingDtos.PageQuery query) {
        return noStore(messaging.history(principal, id, query));
    }

    @PostMapping(ApiPaths.CONVERSATION_MESSAGES)
    ResponseEntity<MessagingDtos.MessageResponse> send(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                        @Valid @RequestBody MessagingDtos.WriteMessage request) {
        var message = messaging.send(principal, id, request);
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(message);
    }

    @PatchMapping(ApiPaths.MESSAGE)
    ResponseEntity<MessagingDtos.MessageResponse> edit(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id,
                                                        @Valid @RequestBody MessagingDtos.WriteMessage request) {
        return noStore(messaging.edit(principal, id, request));
    }

    @DeleteMapping(ApiPaths.MESSAGE)
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        messaging.delete(principal, id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PatchMapping(ApiPaths.CONVERSATION + "/read")
    ResponseEntity<MessagingDtos.ReadResponse> markRead(@AuthenticationPrincipal Jwt principal, @PathVariable UUID id) {
        return noStore(messaging.markRead(principal, id));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
