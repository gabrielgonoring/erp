package company.aura.erp.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthCookieService {

    private final AuthCookieProperties properties;

    @PostConstruct
    public void validateConfiguration() {
        if ("None".equalsIgnoreCase(properties.getSameSite()) && !properties.isSecure()) {
            throw new IllegalStateException(
                    "Configuração inválida de cookie: 'app.cookie.same-site=None' exige 'app.cookie.secure=true'."
            );
        }
    }

    public String getCookieName() {
        return properties.getName();
    }

    public ResponseCookie createAuthCookie(String token) {
        log.debug("createAuthCookie() - cookieName={}, secure={}, sameSite={}, maxAgeSeconds={}",
                properties.getName(), properties.isSecure(), properties.getSameSite(), properties.getMaxAgeSeconds());
        return ResponseCookie.from(properties.getName(), token)
                .httpOnly(true)
                .secure(properties.isSecure())
                .sameSite(properties.getSameSite())
                .path("/")
                .maxAge(Duration.ofSeconds(properties.getMaxAgeSeconds()))
                .build();
    }

    public ResponseCookie createLogoutCookie() {
        log.debug("createLogoutCookie() - cookieName={}, secure={}, sameSite={}",
                properties.getName(), properties.isSecure(), properties.getSameSite());
        return ResponseCookie.from(properties.getName(), "")
                .httpOnly(true)
                .secure(properties.isSecure())
                .sameSite(properties.getSameSite())
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
    }
}
