package company.aura.erp.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class SecuritySecretsValidatorTest {

    @Test
    @DisplayName("Deve rejeitar JWT_SECRET vazio, curto ou igual ao default público em produção")
    void shouldRejectInvalidJwtSecretInProd() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        env.setActiveProfiles("prod");

        JobSecurityProperties jobProps = new JobSecurityProperties();
        jobProps.setApiKey("prod-job-api-key-super-segura-12345");

        SecuritySecretsValidator validator = new SecuritySecretsValidator(env, jobProps);

        // Vazio
        ReflectionTestUtils.setField(validator, "jwtSecret", "");
        assertThrows(IllegalStateException.class, validator::validateOnStartup);

        // Default público legado
        ReflectionTestUtils.setField(validator, "jwtSecret", SecuritySecretsValidator.LEGACY_DEFAULT_JWT_SECRET);
        assertThrows(IllegalStateException.class, validator::validateOnStartup);

        // Curto (< 32 bytes)
        ReflectionTestUtils.setField(validator, "jwtSecret", "chave-curta");
        assertThrows(IllegalStateException.class, validator::validateOnStartup);
    }

    @Test
    @DisplayName("Deve rejeitar JOB_API_KEY vazia, curta ou igual ao default público em produção")
    void shouldRejectInvalidJobApiKeyInProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        JobSecurityProperties jobProps = new JobSecurityProperties();
        SecuritySecretsValidator validator = new SecuritySecretsValidator(env, jobProps);
        ReflectionTestUtils.setField(validator, "jwtSecret", "segredo-jwt-producao-forte-com-mais-de-32-bytes-12345");

        // Nula/vazia
        jobProps.setApiKey(null);
        assertThrows(IllegalStateException.class, validator::validateOnStartup);

        // Default público legado
        jobProps.setApiKey(SecuritySecretsValidator.LEGACY_DEFAULT_JOB_API_KEY);
        assertThrows(IllegalStateException.class, validator::validateOnStartup);

        // Curta (< 24 caracteres)
        jobProps.setApiKey("curta");
        assertThrows(IllegalStateException.class, validator::validateOnStartup);
    }

    @Test
    @DisplayName("Deve aceitar segredos fortes e não padrão em produção")
    void shouldAcceptStrongSecretsInProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        JobSecurityProperties jobProps = new JobSecurityProperties();
        jobProps.setApiKey("prod-job-api-key-super-segura-12345");

        SecuritySecretsValidator validator = new SecuritySecretsValidator(env, jobProps);
        ReflectionTestUtils.setField(validator, "jwtSecret", "segredo-jwt-producao-forte-com-mais-de-32-bytes-12345");

        assertDoesNotThrow(validator::validateOnStartup);
    }

    @Test
    @DisplayName("Deve flexibilizar validação nos perfis dev e test")
    void shouldAllowNonProdProfiles() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        JobSecurityProperties jobProps = new JobSecurityProperties();
        SecuritySecretsValidator validator = new SecuritySecretsValidator(devEnv, jobProps);

        assertDoesNotThrow(validator::validateOnStartup);
    }
}
