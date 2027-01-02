package company.aura.erp.controller;

import company.aura.erp.dto.UserRegistrationRequest;
import company.aura.erp.dto.UserResponse;
import company.aura.erp.dto.auth.ForgotPasswordRequest;
import company.aura.erp.dto.auth.LoginRequest;
import company.aura.erp.dto.auth.LoginResponse;
import company.aura.erp.dto.auth.ResetPasswordRequest;
import company.aura.erp.security.AuthCookieService;
import company.aura.erp.service.AuthService;
import company.aura.erp.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private AuthCookieService authCookieService;

    @InjectMocks
    private AuthController authController;

    @Test
    @DisplayName("Deve chamar authService.login e retornar HTTP 200 com LoginResponse e header Set-Cookie")
    void shouldHandleLogin() {
        LoginRequest request = new LoginRequest("teste@empresa.com", "senha123");
        LoginResponse expectedResponse = new LoginResponse("token", "Bearer", 3600L, null);
        ResponseCookie cookie = ResponseCookie.from("access_token", "token")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/")
                .maxAge(3600)
                .build();
        when(authService.login(request)).thenReturn(expectedResponse);
        when(authCookieService.createAuthCookie("token")).thenReturn(cookie);

        ResponseEntity<LoginResponse> response = authController.login(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(expectedResponse, response.getBody());
        String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("access_token=token"));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("Path=/"));
        assertTrue(setCookie.contains("SameSite=Lax"));
        assertTrue(setCookie.contains("Max-Age=3600"));
        verify(authService).login(request);
        verify(authCookieService).createAuthCookie("token");
    }

    @Test
    @DisplayName("Deve retornar HTTP 204 e limpar o cookie no logout")
    void shouldHandleLogout() {
        ResponseCookie logoutCookie = ResponseCookie.from("access_token", "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        when(authCookieService.createLogoutCookie()).thenReturn(logoutCookie);

        ResponseEntity<Void> response = authController.logout();

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("access_token="));
        assertTrue(setCookie.contains("Max-Age=0"));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("Path=/"));
        verify(authCookieService).createLogoutCookie();
    }

    @Test
    @DisplayName("Deve chamar userService.registerUser e retornar HTTP 201 com UserResponse")
    void shouldHandleRegister() {
        UserRegistrationRequest request = new UserRegistrationRequest("Nome", "teste@empresa.com", "senha123");
        UserResponse expectedResponse = new UserResponse(1L, 10L, "Nome", "teste@empresa.com", "ACTIVE", null, null);
        when(userService.registerUser(request)).thenReturn(expectedResponse);

        ResponseEntity<UserResponse> response = authController.register(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(expectedResponse, response.getBody());
        verify(userService).registerUser(request);
    }

    @Test
    @DisplayName("Deve chamar authService.requestPasswordReset e retornar HTTP 200")
    void shouldHandleForgotPassword() {
        ForgotPasswordRequest request = new ForgotPasswordRequest("teste@empresa.com");

        ResponseEntity<Void> response = authController.forgotPassword(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(authService).requestPasswordReset(request);
    }

    @Test
    @DisplayName("Deve chamar authService.resetPassword e retornar HTTP 200")
    void shouldHandleResetPassword() {
        ResetPasswordRequest request = new ResetPasswordRequest("a".repeat(255), "novaSenhaSegura");

        ResponseEntity<Void> response = authController.resetPassword(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(authService).resetPassword(request);
    }
}
