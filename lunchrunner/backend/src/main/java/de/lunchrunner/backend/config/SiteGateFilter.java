package de.lunchrunner.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Gemeinsames Passwort vor der ganzen Seite. Ist kein Passwort gesetzt, ist der Schutz aus.
 * Nach dem Login liegt im Cookie ein HMAC über das Passwort, nicht das Passwort selbst.
 */
public class SiteGateFilter extends OncePerRequestFilter implements Ordered {

    public static final String COOKIE = "lr_site";
    static final String LOGIN_PATH = "/api/site/login";

    /** Diese Pfade bleiben ohne Passwort erreichbar: Gate-Seite, Styles, Health-Check, Rechtstexte, Gate-Grafiken. */
    private static final List<String> PUBLIC_EXACT = List.of(
            "/gate", "/gate.html", "/styles.css", "/api/health", LOGIN_PATH,
            "/impressum", "/datenschutz", "/impressum.html", "/datenschutz.html", "/favicon.ico");
    private static final List<String> PUBLIC_PREFIX = List.of("/img/brand/");

    private final String password;

    public SiteGateFilter(String password) {
        this.password = password == null ? "" : password.trim();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    public boolean enabled() {
        return !password.isEmpty();
    }

    public String tokenFor(String candidate) {
        return hmac(candidate);
    }

    public boolean matches(String candidate) {
        if (!enabled() || candidate == null) {
            return false;
        }
        return MessageDigest.isEqual(password.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    public boolean validCookie(String token) {
        return enabled() && token != null && MessageDigest.isEqual(
                hmac(password).getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }

    static boolean isPublic(String path) {
        return PUBLIC_EXACT.contains(path) || PUBLIC_PREFIX.stream().anyMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!enabled() || isPublic(request.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }
        if (validCookie(cookieValue(request))) {
            chain.doFilter(request, response);
            return;
        }
        if (request.getRequestURI().startsWith("/api/")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"error\":\"Passwort erforderlich.\"}");
            return;
        }
        response.sendRedirect("/gate.html");
    }

    static String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (COOKIE.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private String hmac(String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal("lr-site-v1".getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(out);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
