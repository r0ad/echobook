package io.r0ad.echobook.presentation.web;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 桌面/移动端 WebView 跨源调用 API 的放行名单。
 *
 * <p>Tauri 2 在 Windows 的 WebView 来源是 {@code http://tauri.localhost}，macOS/iOS 为
 * {@code https://tauri.localhost}；{@code tauri://localhost} 保留给旧配置。开发服务器 5173
 * 也默认放行，方便直接以绝对地址调试。名单可用 {@code echobook.cors.allowed-origins}
 * 覆盖（逗号分隔），生产自托管时按实际来源改。</p>
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final List<String> allowedOrigins;

    public WebConfig(
            @Value("${echobook.cors.allowed-origins:http://tauri.localhost,https://tauri.localhost,tauri://localhost,http://127.0.0.1:5173,http://localhost:5173}")
            String allowedOrigins) {
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins.toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("X-Request-Id", "X-Preview-Pages", "X-Preview-Unoutlined-Stories")
                .maxAge(3600);
    }
}
