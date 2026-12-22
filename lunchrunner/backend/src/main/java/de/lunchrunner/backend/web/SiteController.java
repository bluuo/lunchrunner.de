package de.lunchrunner.backend.web;

import de.lunchrunner.backend.config.SiteGateFilter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/site")
public class SiteController {

    private static final int MAX_AGE = 60 * 60 * 24 * 30;

    private final SiteGateFilter gate;

    public SiteController(SiteGateFilter gate) {
        this.gate = gate;
    }

    @PostMapping("/login")
    public Map<String, String> login(@RequestBody Map<String, String> body, HttpServletResponse response) {
        if (!gate.enabled()) {
            return Map.of("status", "ok");
        }
        if (!gate.matches(body == null ? null : body.get("password"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Das Passwort stimmt nicht.");
        }
        Cookie cookie = new Cookie(SiteGateFilter.COOKIE, gate.tokenFor(body.get("password")));
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath("/");
        cookie.setMaxAge(MAX_AGE);
        cookie.setAttribute("SameSite", "Strict");
        response.addCookie(cookie);
        return Map.of("status", "ok");
    }
}
