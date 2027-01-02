package company.aura.erp.security;

import io.jsonwebtoken.io.Decoders;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;

/**
 * Valida no startup que os segredos críticos (JWT e Job API Key) estejam configurados
 * e não utilizem valores padrão públicos em ambientes produtivos.
 */
@Slf4j
@Component
@Lazy(false)
@RequiredArgsConstructor
public class SecuritySecretsValidator {

    static final String LEGACY_DEFAULT_JWT_SECRET =
            "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";
    static final String LEGACY_DEFAULT_JOB_API_KEY = "aura-erp-job-secret-key-default";
    private static final int MIN_JWT_SECRET_BYTES = 32;
    private static final int MIN_JOB_API_KEY_LENGTH = 24;
    private static final Set<String> NON_PROD_PROFILES = Set.of("dev", "test");

    private final Environment environment;
    private final JobSecurityProperties jobSecurityProperties;

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @PostConstruct
    public void validateOnStartup() {
        if (isNonProdProfileActive()) {
            log.debug("validateOnStartup() - Perfil não produtivo ativo; validação estrita de segredos flexibilizada.");
            return;
        }

        validateJwtSecret();
        validateJobApiKey();
        log.info("validateOnStartup() - Validação de segredos de segurança concluída com sucesso.");
    }

    private boolean isNonProdProfileActive() {
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(NON_PROD_PROFILES::contains);
    }

    private void validateJwtSecret() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "Configuração inválida: 'JWT_SECRET' é obrigatório e não pode estar vazio fora dos perfis dev/test."
            );
        }
        if (LEGACY_DEFAULT_JWT_SECRET.equals(jwtSecret.trim())) {
            throw new IllegalStateException(
                    "Configuração insegura: 'JWT_SECRET' não pode utilizar o segredo padrão público."
            );
        }
        byte[] keyBytes = decodeJwtKeyBytes(jwtSecret.trim());
        if (keyBytes.length < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException(
                    "Configuração insegura: 'JWT_SECRET' deve possuir ao menos 32 bytes (256 bits) para assinatura HMAC."
            );
        }
    }

    private void validateJobApiKey() {
        String apiKey = jobSecurityProperties.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Configuração inválida: 'JOB_API_KEY' é obrigatório e não pode estar vazio fora dos perfis dev/test."
            );
        }
        String trimmed = apiKey.trim();
        if (LEGACY_DEFAULT_JOB_API_KEY.equals(trimmed)) {
            throw new IllegalStateException(
                    "Configuração insegura: 'JOB_API_KEY' não pode utilizar o segredo padrão público."
            );
        }
        if (trimmed.length() < MIN_JOB_API_KEY_LENGTH) {
            throw new IllegalStateException(
                    "Configuração insegura: 'JOB_API_KEY' deve possuir ao menos " + MIN_JOB_API_KEY_LENGTH + " caracteres."
            );
        }
    }

    private byte[] decodeJwtKeyBytes(String secret) {
        try {
            return Decoders.BASE64.decode(secret);
        } catch (Exception e) {
            return secret.getBytes(StandardCharsets.UTF_8);
        }
    }
}
