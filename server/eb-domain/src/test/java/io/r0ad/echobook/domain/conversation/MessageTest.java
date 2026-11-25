package io.r0ad.echobook.domain.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MessageTest {

  private static final Instant NOW = Instant.parse("2026-11-25T00:00:00Z");

  @Test
  void userMessageIsTrimmed() {
    Message message = Message.user("m1", "c1", "t1", "  后来呢？  ", NOW);

    assertThat(message.content()).isEqualTo("后来呢？");
    assertThat(message.role()).isEqualTo(MessageRole.USER);
  }

  @Test
  void blankContentRejected() {
    assertThatThrownBy(() -> Message.user("m1", "c1", "t1", "   ", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void tooLongContentRejected() {
    assertThatThrownBy(() -> Message.user("m1", "c1", "t1", "字".repeat(2001), NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void assistantAndSystemFactoriesUseExpectedRole() {
    assertThat(Message.assistant("m2", "c1", "t1", "那年你几岁？", NOW).role())
        .isEqualTo(MessageRole.ASSISTANT);
    assertThat(Message.system("m3", "c1", "t1", "今天先到这", NOW).role())
        .isEqualTo(MessageRole.SYSTEM);
  }
}
