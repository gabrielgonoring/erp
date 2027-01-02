package company.aura.erp.security;

import company.aura.erp.controller.AuthController;
import company.aura.erp.dto.UserResponse;
import company.aura.erp.dto.auth.LoginRequest;
import company.aura.erp.dto.auth.LoginResponse;
import company.aura.erp.entity.UserEntity;
import company.aura.erp.service.AuthService;
import company.aura.erp.service.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class JwtCookieAuthenticationTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private CustomUserDetailsService userDetailsService;

    private JwtService jwtService;
    private AuthCookieService authCookieService;
    private MockMvc mockMvc;
    private String validToken;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secretKey", "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 86400000L);

        AuthCookieProperties cookieProperties = new AuthCookieProperties();
        cookieProperties.setName("access_token");
        cookieProperties.setSecure(true);
        cookieProperties.setSameSite("None");
        cookieProperties.setMaxAgeSeconds(86400);
        authCookieService = new AuthCookieService(cookieProperties);

        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(jwtService, userDetailsService, authCookieService);
        CookieCsrfOriginFilter csrfFilter = new CookieCsrfOriginFilter("https://app.aura.com.br");

        AuthController authController = new AuthController(authService, userService, authCookieService);
        TestProtectedController protectedController = new TestProtectedController();

        mockMvc = MockMvcBuilders.standaloneSetup(authController, protectedController)
                .addFilters(jwtFilter, csrfFilter)
                .build();

        UserPrincipal principal = UserPrincipal.create(UserEntity.builder()
                .id(1L)
                .companyId(10L)
                .name("Admin")
                .email("admin@aura.com.br")
                .passwordHash("hash")
                .status("ACTIVE")
                .build());
        validToken = jwtService.generateToken(principal);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Login deve retornar token no JSON e Set-Cookie HttpOnly com SameSite=None e Secure")
    void shouldReturnJsonTokenAndSetCookieOnLogin() throws Exception {
        UserResponse user = new UserResponse(1L, 10L, "Admin", "admin@aura.com.br", "ACTIVE", null, null);
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new LoginResponse(validToken, "Bearer", 86400000L, user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@aura.com.br\",\"password\":\"senha123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value(validToken))
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andExpect(cookie().value("access_token", validToken))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(cookie().secure("access_token", true))
                .andExpect(cookie().path("access_token", "/"))
                .andExpect(cookie().sameSite("access_token", "None"))
                .andExpect(cookie().maxAge("access_token", 86400));
    }

    @Test
    @DisplayName("Logout deve retornar 204 e limpar o cookie access_token com Max-Age=0")
    void shouldClearCookieOnLogout() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE))
                .andExpect(cookie().value("access_token", ""))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(cookie().secure("access_token", true))
                .andExpect(cookie().path("access_token", "/"))
                .andExpect(cookie().sameSite("access_token", "None"))
                .andExpect(cookie().maxAge("access_token", 0));
    }

    @Test
    @DisplayName("Deve autenticar requisição protegida usando apenas o cookie access_token")
    void shouldAuthenticateUsingCookieWithoutAuthorizationHeader() throws Exception {
        UserPrincipal principal = UserPrincipal.create(UserEntity.builder()
                .id(1L)
                .companyId(10L)
                .name("Admin")
                .email("admin@aura.com.br")
                .passwordHash("hash")
                .status("ACTIVE")
                .build());
        when(userDetailsService.loadUserByUsername("admin@aura.com.br")).thenReturn(principal);

        mockMvc.perform(get("/api/test/me")
                        .cookie(new Cookie("access_token", validToken)))
                .andExpect(status().isOk())
                .andExpect(content().string("admin@aura.com.br"));
    }

    @Test
    @DisplayName("Deve manter fallback de autenticação via header Authorization Bearer")
    void shouldAuthenticateUsingBearerFallback() throws Exception {
        UserPrincipal principal = UserPrincipal.create(UserEntity.builder()
                .id(1L)
                .companyId(10L)
                .name("Admin")
                .email("admin@aura.com.br")
                .passwordHash("hash")
                .status("ACTIVE")
                .build());
        when(userDetailsService.loadUserByUsername("admin@aura.com.br")).thenReturn(principal);

        mockMvc.perform(get("/api/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(content().string("admin@aura.com.br"));
    }

    @Test
    @DisplayName("Deve bloquear mutação autenticada por cookie sem Origin autorizado e permitir com Origin válido")
    void shouldEnforceCsrfOriginCheckOnlyForCookieMutatingRequests() throws Exception {
        UserPrincipal principal = UserPrincipal.create(UserEntity.builder()
                .id(1L)
                .companyId(10L)
                .name("Admin")
                .email("admin@aura.com.br")
                .passwordHash("hash")
                .status("ACTIVE")
                .build());
        when(userDetailsService.loadUserByUsername("admin@aura.com.br")).thenReturn(principal);

        // Sem Origin -> 403
        mockMvc.perform(post("/api/test/action")
                        .cookie(new Cookie("access_token", validToken)))
                .andExpect(status().isForbidden());

        SecurityContextHolder.clearContext();

        // Com Origin permitido -> 200
        mockMvc.perform(post("/api/test/action")
                        .header("Origin", "https://app.aura.com.br")
                        .cookie(new Cookie("access_token", validToken)))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));

        SecurityContextHolder.clearContext();

        // Via Bearer sem Origin -> 200 (fallback mobile/Swagger/Postman)
        mockMvc.perform(post("/api/test/action")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    @RestController
    static class TestProtectedController {

        @GetMapping("/api/test/me")
        public String me() {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            return authentication != null ? authentication.getName() : "anonymous";
        }

        @PostMapping("/api/test/action")
        public String action() {
            return "ok";
        }
    }
}
