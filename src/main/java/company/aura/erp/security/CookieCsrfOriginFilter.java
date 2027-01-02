package company.aura.erp.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Protege requisições mutantes autenticadas via cookie HttpOnly contra CSRF
 * validando o header Origin (ou Referer) contra as origens permitidas de CORS.
 * Requisições autenticadas via Authorization: Bearer não são bloqueadas.
 */
@Slf4j
@Component
public class CookieCsrfOriginFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final Set<String> allowedOrigins;

    public CookieCsrfOriginFilter(@Value("${cors.allowed-origins:http://localhost:5173}") String allowedOriginsRaw) {
        this.allowedOrigins = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .map(this::normalizeOrigin)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return true;
        }
        String path = resolvePath(request);
        if (path.startsWith("/api/auth/") || path.startsWith("/api/jobs")) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return true;
        }
        Object authSource = request.getAttribute(JwtAuthenticationFilter.AUTH_SOURCE_ATTRIBUTE);
        return !JwtAuthenticationFilter.AUTH_SOURCE_COOKIE.equals(authSource);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        String requestOrigin = extractRequestOrigin(request);
        if (requestOrigin == null || !allowedOrigins.contains(requestOrigin)) {
            log.warn("Bloqueio CSRF por origem inválida/ausente em requisição autenticada por cookie: method={}, path={}, origin={}",
                    request.getMethod(), resolvePath(request), requestOrigin);
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Forbidden\",\"description\":\"Origem da requisição não autorizada para autenticação via cookie.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String extractRequestOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin != null && !origin.isBlank()) {
            return normalizeOrigin(origin);
        }
        String referer = request.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(referer.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort();
            String base = uri.getScheme() + "://" + uri.getHost() + (port != -1 ? ":" + port : "");
            return normalizeOrigin(base);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String normalizeOrigin(String origin) {
        String trimmed = origin.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private String resolvePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isBlank()) {
            path = request.getRequestURI();
        }
        return path != null ? path : "";
    }
}
