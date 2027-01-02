package company.aura.erp.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.junit.jupiter.api.Assertions.*;

class AuthCookieServiceTest {

    @Test
    @DisplayName("Deve gerar cookie HttpOnly de autenticação com atributos de produção cross-site")
    void shouldCreateAuthCookieWithProductionAttributes() {
        AuthCookieProperties properties = new AuthCookieProperties();
        properties.setName("access_token");
        properties.setSecure(true);
        properties.setSameSite("None");
        properties.setMaxAgeSeconds(86400);

        AuthCookieService service = new AuthCookieService(properties);
        service.validateConfiguration();

        ResponseCookie cookie = service.createAuthCookie("jwt-token-123");

        assertEquals("access_token", cookie.getName());
        assertEquals("jwt-token-123", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());
        assertEquals("None", cookie.getSameSite());
        assertEquals("/", cookie.getPath());
        assertEquals(86400, cookie.getMaxAge().getSeconds());
    }

    @Test
    @DisplayName("Deve gerar cookie de logout com Max-Age=0 e mesmos atributos de segurança")
    void shouldCreateLogoutCookieExpiringImmediately() {
        AuthCookieProperties properties = new AuthCookieProperties();
        properties.setName("access_token");
        properties.setSecure(true);
        properties.setSameSite("None");

        AuthCookieService service = new AuthCookieService(properties);
        ResponseCookie cookie = service.createLogoutCookie();

        assertEquals("access_token", cookie.getName());
        assertEquals("", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());
        assertEquals("None", cookie.getSameSite());
        assertEquals("/", cookie.getPath());
        assertEquals(0, cookie.getMaxAge().getSeconds());
    }

    @Test
    @DisplayName("Deve rejeitar configuração SameSite=None quando secure=false")
    void shouldRejectSameSiteNoneWithoutSecure() {
        AuthCookieProperties properties = new AuthCookieProperties();
        properties.setSameSite("None");
        properties.setSecure(false);

        AuthCookieService service = new AuthCookieService(properties);

        IllegalStateException ex = assertThrows(IllegalStateException.class, service::validateConfiguration);
        assertTrue(ex.getMessage().contains("same-site=None"));
    }
}
