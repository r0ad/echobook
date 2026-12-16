package io.r0ad.echobook.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class OpenAiReplyGeneratorTest {

  private HttpServer server;

  @AfterEach
  void stopServer() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void parsesOpenAiCompatibleResponse() throws IOException {
    startServer(
        exchange -> {
          readBody(exchange);
          respond(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"你提到的「城南电影院」，散场时是谁陪你走回去的？\"}}]}");
        });

    ReplyGenerator.Reply reply = generator(Duration.ofSeconds(2)).generate(prompt());

    assertThat(reply.fallback()).isFalse();
    assertThat(reply.model()).isEqualTo("deepseek-v4-flash");
    assertThat(reply.text()).contains("城南电影院");
  }

  @Test
  void timeoutFallsBackWithoutThrowing() throws IOException {
    startServer(
        exchange -> {
          readBody(exchange);
          try {
            Thread.sleep(600);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          respond(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"太慢了\"}}]}");
        });

    ReplyGenerator.Reply reply = generator(Duration.ofMillis(150)).generate(prompt());

    assertThat(reply.fallback()).isTrue();
    assertThat(reply.text()).startsWith("[降级]");
    assertThat(reply.text()).contains("「");
    assertThat(reply.text()).contains("星星");
  }

  @Test
  void serverErrorFallsBack() throws IOException {
    startServer(
        exchange -> {
          readBody(exchange);
          respond(exchange, 500, "{\"error\":\"boom\"}");
        });

    ReplyGenerator.Reply reply = generator(Duration.ofSeconds(2)).generate(prompt());

    assertThat(reply.fallback()).isTrue();
    assertThat(reply.text()).startsWith("[降级]");
  }

  @Test
  void sendsConfirmedMemoryContextToModel() throws IOException {
    AtomicReference<String> requestBody = new AtomicReference<>("");
    startServer(
        exchange -> {
          requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          respond(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"后来去过城南电影院吗？\"}}]}");
        });
    ReplyGenerator.Prompt prompt =
        new ReplyGenerator.Prompt(
            "我的一生",
            List.of("小时候去城南电影院。"),
            "后来呢",
            1,
            List.of("[地点] 城南电影院 — 出处：讲述 story-1「去城南电影院看电影」"));

    ReplyGenerator.Reply reply = generator(Duration.ofSeconds(2)).generate(prompt);

    assertThat(reply.fallback()).isFalse();
    assertThat(requestBody.get())
        .contains("这本书里已确认的记忆（仅作为事实，不要编造）：")
        .contains("- [地点] 城南电影院 — 出处：讲述 story-1「去城南电影院看电影」");
  }

  private ReplyGenerator generator(Duration timeout) {
    AiProperties properties = new AiProperties();
    properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
    properties.setApiKey("test-key");
    properties.setTimeout(timeout);
    return new OpenAiReplyGenerator(properties, RestClient.builder());
  }

  private static ReplyGenerator.Prompt prompt() {
    return new ReplyGenerator.Prompt(
        "我的一生",
        List.of("小时候最难忘的是去城南电影院看露天电影，散场时天上都是星星。"),
        "那年夏天",
        1);
  }

  private void startServer(HttpHandler handler) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/chat/completions", handler);
    server.start();
  }

  private static void readBody(HttpExchange exchange) throws IOException {
    exchange.getRequestBody().readAllBytes();
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
