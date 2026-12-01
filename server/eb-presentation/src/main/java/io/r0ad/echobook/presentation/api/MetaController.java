package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.common.ApiResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MetaController {

  private final String appName;
  private final String version;
  private final Environment environment;

  public MetaController(
      @Value("${spring.application.name:echobook}") String appName,
      @Value("${echobook.version:0.1.0-SNAPSHOT}") String version,
      Environment environment) {
    this.appName = appName;
    this.version = version;
    this.environment = environment;
  }

  @GetMapping("/meta")
  public ApiResponse<Map<String, Object>> meta() {
    List<String> profiles = Arrays.asList(environment.getActiveProfiles());
    String mode = aiMode();
    List<String> capabilities =
        "llm".equals(mode)
            ? List.of("text-capture", "photo-upload", "books", "ai")
            : List.of("text-capture", "photo-upload", "books");
    return ApiResponse.ok(
        Map.of(
            "app", appName,
            "version", version,
            "profile", profiles.isEmpty() ? List.of("default") : profiles,
            "java", System.getProperty("java.version"),
            "capabilities", capabilities,
            "ai", Map.of("mode", mode, "model", aiModel())));
  }

  /** 与 AiProperties.usable() 同规则；只暴露模式，不暴露 key 与端点。 */
  private String aiMode() {
    boolean enabled = Boolean.parseBoolean(environment.getProperty("echobook.ai.enabled", "true"));
    String key = environment.getProperty("echobook.ai.api-key", "");
    String baseUrl = environment.getProperty("echobook.ai.base-url", "");
    return enabled && !key.isBlank() && !baseUrl.isBlank() ? "llm" : "stub";
  }

  private String aiModel() {
    return environment.getProperty("echobook.ai.model", "deepseek-v4-flash");
  }
}
