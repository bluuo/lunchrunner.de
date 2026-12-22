package de.lunchrunner.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SiteGateFilterTest {

    private final SiteGateFilter gate = new SiteGateFilter("dqm");

    private MockHttpServletResponse run(String path, Cookie... cookies) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
        if (cookies.length > 0) {
            req.setCookies(cookies);
        }
        MockHttpServletResponse res = new MockHttpServletResponse();
        gate.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void sperrtSeiteOhneCookieUmAufGate() throws Exception {
        MockHttpServletResponse res = run("/");
        assertThat(res.getRedirectedUrl()).isEqualTo("/gate.html");
    }

    @Test
    void sperrtApiOhneCookieMit401() throws Exception {
        assertThat(run("/api/products").getStatus()).isEqualTo(401);
        assertThat(run("/api/admin/products").getStatus()).isEqualTo(401);
    }

    @Test
    void lasstOeffentlicheWegeDurch() throws Exception {
        for (String p : new String[]{"/gate", "/styles.css", "/api/health", "/api/site/login", "/impressum", "/datenschutz", "/img/brand/header.webp"}) {
            assertThat(run(p).getRedirectedUrl()).as(p).isNull();
            assertThat(run(p).getStatus()).as(p).isEqualTo(200);
        }
    }

    @Test
    void akzeptiertGueltigesCookie() throws Exception {
        Cookie ok = new Cookie(SiteGateFilter.COOKIE, gate.tokenFor("dqm"));
        assertThat(run("/api/products", ok).getStatus()).isEqualTo(200);
        assertThat(run("/", ok).getRedirectedUrl()).isNull();
    }

    @Test
    void lehntFalschesCookieAb() throws Exception {
        Cookie bad = new Cookie(SiteGateFilter.COOKIE, gate.tokenFor("falsch"));
        assertThat(run("/api/products", bad).getStatus()).isEqualTo(401);
    }

    @Test
    void prueftPasswortKonstantZeit() {
        assertThat(gate.matches("dqm")).isTrue();
        assertThat(gate.matches("DQM")).isFalse();
        assertThat(gate.matches("")).isFalse();
        assertThat(gate.matches(null)).isFalse();
    }

    @Test
    void schutzIstAusOhnePasswort() throws Exception {
        SiteGateFilter off = new SiteGateFilter("");
        assertThat(off.enabled()).isFalse();
        MockHttpServletResponse res = new MockHttpServletResponse();
        off.doFilter(new MockHttpServletRequest("GET", "/"), res, new MockFilterChain());
        assertThat(res.getRedirectedUrl()).isNull();
    }
}
