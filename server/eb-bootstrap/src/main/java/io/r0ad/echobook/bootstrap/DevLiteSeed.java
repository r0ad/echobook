package io.r0ad.echobook.bootstrap;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.domain.auth.PasswordHasher;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** dev-lite 种子：演示用户 + 一本示例书。幂等，可反复启动。 */
@Component
@ConditionalOnProperty(name = "echobook.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DevLiteSeed implements ApplicationRunner {

  public static final String DEMO_EMAIL = "demo@echobook.local";
  public static final String DEMO_PASSWORD = "demo1234";
  private static final Logger log = LoggerFactory.getLogger(DevLiteSeed.class);

  private final UserRepository users;
  private final BookService books;
  private final PasswordHasher hasher;

  public DevLiteSeed(UserRepository users, BookService books, PasswordHasher hasher) {
    this.users = users;
    this.books = books;
    this.hasher = hasher;
  }

  @Override
  public void run(ApplicationArguments args) {
    User user = users.findByEmail(DEMO_EMAIL).orElse(null);
    if (user == null) {
      user = new User(
          UUID.randomUUID().toString(),
          DEMO_EMAIL,
          "演示用户",
          Instant.now(),
          hasher.hash(DEMO_PASSWORD));
      users.save(user);
      log.info("dev-lite seed: created demo account {}", DEMO_EMAIL);
    } else if (!user.hasPassword()) {
      user = user.withPasswordHash(hasher.hash(DEMO_PASSWORD));
      users.save(user);
      log.info("dev-lite seed: set demo account password");
    }

    if (books.listForUser(user.id()).isEmpty()) {
      books.create(user.id(), "我的一生", "口述回忆录", "给家人留一份可以翻开的人生");
      log.info("dev-lite seed: created demo book for {}", DEMO_EMAIL);
    }
  }
}
