package io.r0ad.echobook.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.r0ad.echobook.domain.user.UserRepository;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:selfhost_profile;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "ECHOBOOK_DB_URL=jdbc:mariadb://mysql:3306/echobook",
    "ECHOBOOK_DB_USER=echobook",
    "ECHOBOOK_DB_PASSWORD=test-db-password",
    "ECHOBOOK_JWT_SECRET=test-jwt-secret-for-selfhost-profile-at-least-32-bytes",
    "ECHOBOOK_STORAGE_ROOT=target/selfhost-test-uploads",
    "ECHOBOOK_CORS_ALLOWED_ORIGINS=http://localhost:18090"
})
@ActiveProfiles("prod")
class SelfHostProfileTest {

    @Autowired
    private Environment environment;

    @Autowired
    private UserRepository users;

    @Test
    void prodProfileDisablesDemoSeedAndReadsRuntimeEnvironment() {
        assertTrue(environment.matchesProfiles("prod"));
        assertEquals("false", environment.getProperty("echobook.seed.enabled"));
        assertFalse(environment.getProperty("echobook.seed.enabled", Boolean.class, true));
        assertEquals("target/selfhost-test-uploads", environment.getProperty("echobook.storage.local-root"));
        assertEquals("http://localhost:18090", environment.getProperty("echobook.cors.allowed-origins"));
        assertTrue(users.findByEmail(DevLiteSeed.DEMO_EMAIL).isEmpty());
    }

    @Test
    void prodConfigurationRequiresExternalDatabasePasswordAndJwtSecret() throws IOException {
        ClassPathResource resource = new ClassPathResource("application-prod.yml");
        assertTrue(resource.exists(), "application-prod.yml 必须存在");
        PropertySource<?> source = new YamlPropertySourceLoader().load("prod", resource).get(0);

        assertEquals("${ECHOBOOK_DB_URL}", source.getProperty("spring.datasource.url"));
        assertEquals("${ECHOBOOK_DB_PASSWORD}", source.getProperty("spring.datasource.password"));
        assertEquals("${ECHOBOOK_JWT_SECRET}", source.getProperty("echobook.auth.jwt-secret"));
        assertEquals("org.mariadb.jdbc.Driver", source.getProperty("spring.datasource.driver-class-name"));
        assertEquals(Boolean.FALSE, source.getProperty("echobook.seed.enabled"));
        assertEquals("${ECHOBOOK_STORAGE_ROOT:./data/uploads}", source.getProperty("echobook.storage.local-root"));
    }
}
