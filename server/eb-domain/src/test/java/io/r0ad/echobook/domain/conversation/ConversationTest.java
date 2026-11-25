package io.r0ad.echobook.domain.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class ConversationTest {

  private static final Instant NOW = Instant.parse("2026-11-25T00:00:00Z");

  @Test
  void newConversationStartsIdle() {
    Conversation conversation = Conversation.create("c1", "b1", "u1", NOW);

    assertThat(conversation.state()).isEqualTo(ConversationState.IDLE);
    assertThat(conversation.lastTurnId()).isNull();
    assertThat(conversation.createdAt()).isEqualTo(NOW);
  }

  @Test
  void withStateKeepsIdentityAndAdvancesUpdatedAt() {
    Conversation conversation = Conversation.create("c1", "b1", null, NOW);
    Instant later = NOW.plusSeconds(60);

    Conversation paused = conversation.withState(ConversationState.PAUSED, later);

    assertThat(paused.id()).isEqualTo("c1");
    assertThat(paused.state()).isEqualTo(ConversationState.PAUSED);
    assertThat(paused.updatedAt()).isEqualTo(later);
  }

  @Test
  void lastTurnIsRecorded() {
    Conversation conversation = Conversation.create("c1", "b1", null, NOW);

    Conversation updated = conversation.withLastTurn("t1", NOW.plusSeconds(1));

    assertThat(updated.lastTurnId()).isEqualTo("t1");
    assertThat(updated.state()).isEqualTo(ConversationState.IDLE);
  }

  @Test
  void blankBookIdRejected() {
    assertThatThrownBy(() -> Conversation.create("c1", "  ", null, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void nullStateRejected() {
    assertThatThrownBy(
            () -> new Conversation("c1", "b1", null, null, null, NOW, NOW))
        .isInstanceOf(NullPointerException.class);
  }
}
