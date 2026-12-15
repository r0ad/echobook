package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.ai.AiRuntimeStatus;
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
  private final AiRuntimeStatus aiRuntimeStatus;

  public MetaController(
      @Value("${spring.application.name:echobook}") String appName,
      @Value("${echobook.version:0.1.0-SNAPSHOT}") String version,
      Environment environment,
      AiRuntimeStatus aiRuntimeStatus) {
    this.appName = appName;
    this.version = version;
    this.environment = environment;
    this.aiRuntimeStatus = aiRuntimeStatus;
  }

  @GetMapping("/meta")
  public ApiResponse<Map<String, Object>> meta() {
    List<String> profiles = Arrays.asList(environment.getActiveProfiles());
    boolean usable = aiRuntimeStatus.usable();
    String mode = usable ? "llm" : "stub";
    List<String> capabilities =
        usable
            ? List.of("text-capture", "photo-upload", "books", "ai")
            : List.of("text-capture", "photo-upload", "books");
    return ApiResponse.ok(
        Map.of(
            "app", appName,
            "version", version,
            "profile", profiles.isEmpty() ? List.of("default") : profiles,
            "java", System.getProperty("java.version"),
            "capabilities", capabilities,
            "ai", Map.of("mode", mode, "model", aiRuntimeStatus.model())));
  }
}
