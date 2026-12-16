package io.r0ad.echobook.bootstrap;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProdEnvironmentRequirementsTest {

    @Test
    void namesEveryMissingRequiredEnvironmentVariable() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("ECHOBOOK_DB_URL", "jdbc:mariadb://db/echobook");
        ProdEnvironmentRequirements requirements = new ProdEnvironmentRequirements();
        requirements.setEnvironment(environment);

        IllegalStateException error = assertThrows(
            IllegalStateException.class, () -> requirements.postProcessBeanFactory(null));

        assertTrue(error.getMessage().contains("ECHOBOOK_DB_PASSWORD"));
        assertTrue(error.getMessage().contains("ECHOBOOK_JWT_SECRET"));
        assertFalse(error.getMessage().contains("ECHOBOOK_DB_URL"));
        assertFalse(error.getMessage().contains("jdbc:mariadb://db/echobook"));
    }

    @Test
    void rejectsBlankRequiredValues() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("ECHOBOOK_DB_URL", "jdbc:mariadb://db/echobook")
            .withProperty("ECHOBOOK_DB_PASSWORD", "  ")
            .withProperty("ECHOBOOK_JWT_SECRET", "");
        ProdEnvironmentRequirements requirements = new ProdEnvironmentRequirements();
        requirements.setEnvironment(environment);

        IllegalStateException error = assertThrows(
            IllegalStateException.class, () -> requirements.postProcessBeanFactory(null));

        assertTrue(error.getMessage().contains("ECHOBOOK_DB_PASSWORD"));
        assertTrue(error.getMessage().contains("ECHOBOOK_JWT_SECRET"));
    }

    @Test
    void acceptsExplicitRuntimeSecretsWithoutEchoingThem() {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("ECHOBOOK_DB_URL", "jdbc:mariadb://db/echobook")
            .withProperty("ECHOBOOK_DB_PASSWORD", "test-db-password")
            .withProperty("ECHOBOOK_JWT_SECRET", "test-jwt-secret-for-prod-check-at-least-32-bytes");
        ProdEnvironmentRequirements requirements = new ProdEnvironmentRequirements();
        requirements.setEnvironment(environment);

        assertDoesNotThrow(() -> requirements.postProcessBeanFactory(null));
    }
}
