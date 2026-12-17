package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.conversation.ConversationDetail;
import io.r0ad.echobook.application.conversation.ConversationService;
import io.r0ad.echobook.application.conversation.ConversationTurn;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.Message;
import io.r0ad.echobook.domain.conversation.MessageRole;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1")
public class ConversationController {

  private static final int DELTA_CHARS = 12;

  private final ConversationService conversations;
  private final CurrentUserResolver currentUser;

  public ConversationController(
      ConversationService conversations, CurrentUserResolver currentUser) {
    this.conversations = conversations;
    this.currentUser = currentUser;
  }

  @PostMapping("/books/{bookId}/conversations")
  public ResponseEntity<ApiResponse<Views.ConversationView>> create(
      @PathVariable String bookId,
      @Valid @RequestBody(required = false) CreateConversationRequest body,
      HttpServletRequest request) {
    User user = currentUser.resolve(request);
    String storytellerId = body == null ? null : body.storytellerId();
    Conversation conversation = conversations.create(user.id(), bookId, storytellerId);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(Views.ConversationView.of(conversation)));
  }

  @GetMapping("/conversations/{conversationId}")
  public ApiResponse<Views.ConversationDetailView> get(
      @PathVariable String conversationId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    ConversationDetail detail = conversations.detail(user.id(), conversationId);
    return ApiResponse.ok(Views.ConversationDetailView.of(detail));
  }

  @PostMapping("/conversations/{conversationId}/messages")
  public ResponseEntity<ApiResponse<Views.ConversationTurnView>> postMessage(
      @PathVariable String conversationId,
      @Valid @RequestBody PostMessageRequest body,
      HttpServletRequest request) {
    User user = currentUser.resolve(request);
    ConversationTurn turn = conversations.postMessage(user.id(), conversationId, body.content());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(Views.ConversationTurnView.of(turn)));
  }

  @PostMapping("/conversations/{conversationId}:pause")
  public ApiResponse<Views.ConversationView> pause(
      @PathVariable String conversationId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(Views.ConversationView.of(conversations.pause(user.id(), conversationId)));
  }

  @PostMapping("/conversations/{conversationId}:import-to-book")
  public ApiResponse<List<Views.StoryView>> importToBook(
      @PathVariable String conversationId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    List<Views.StoryView> imported =
        conversations.importToBook(user.id(), conversationId).stream()
            .map(Views.StoryView::of)
            .toList();
    return ApiResponse.ok(imported);
  }

  @GetMapping(
      value = "/conversations/{conversationId}/stream",
      produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  public SseEmitter stream(
      @PathVariable String conversationId, HttpServletRequest request) throws IOException {
    User user = currentUser.resolve(request);
    ConversationDetail detail = conversations.detail(user.id(), conversationId);
    Message last =
        detail.messages().stream()
            .filter(message -> message.role() != MessageRole.USER)
            .reduce((earlier, later) -> later)
            .orElse(null);
    if (last == null) {
      last = conversations.openingMessage(user.id(), conversationId);
    }

    SseEmitter emitter = new SseEmitter(30_000L);
    emitter.send(
        SseEmitter.event()
            .name("conversation.state")
            .data(Map.of("state", detail.conversation().state().name().toLowerCase())));
    for (String delta : deltas(last.content())) {
      emitter.send(SseEmitter.event().name("message.delta").data(Map.of("text", delta)));
    }
    emitter.send(
        SseEmitter.event()
            .name("message.done")
            .data(
                Map.of(
                    "messageId", last.id(),
                    "turnId", last.turnId(),
                    "role", last.role().name().toLowerCase(Locale.ROOT))));
    emitter.complete();
    return emitter;
  }

  private static List<String> deltas(String content) {
    List<String> chunks = new ArrayList<>();
    String text = content == null ? "" : content;
    for (int i = 0; i < text.length(); i += DELTA_CHARS) {
      chunks.add(text.substring(i, Math.min(text.length(), i + DELTA_CHARS)));
    }
    return chunks;
  }
}
