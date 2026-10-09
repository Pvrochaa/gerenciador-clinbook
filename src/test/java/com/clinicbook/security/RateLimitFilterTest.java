package com.clinicbook.security;

import com.clinicbook.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private static RateLimitFilter filter(boolean trustForwardedFor) {
        var limits = new AppProperties.RateLimit(true, trustForwardedFor, 2, 1, 3, 2);
        return new RateLimitFilter(new AppProperties(null, null, null, null, null, limits));
    }

    private static int call(RateLimitFilter f, String method, String path, String ip, String xff) throws Exception {
        var req = new MockHttpServletRequest(method, path);
        req.setRemoteAddr(ip);
        if (xff != null) {
            req.addHeader("X-Forwarded-For", xff);
        }
        var res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    void bloqueiaAposOLimiteDeAgendamentosPorIp() throws Exception {
        var f = filter(false);
        String path = "/api/public/clinica/appointments";

        assertThat(call(f, "POST", path, "1.1.1.1", null)).isEqualTo(200);
        assertThat(call(f, "POST", path, "1.1.1.1", null)).isEqualTo(200);
        assertThat(call(f, "POST", path, "1.1.1.1", null)).isEqualTo(429);
        // outro IP não é afetado
        assertThat(call(f, "POST", path, "2.2.2.2", null)).isEqualTo(200);
    }

    @Test
    void respostaDe429TemRetryAfter() throws Exception {
        var f = filter(false);
        call(f, "DELETE", "/api/public/appointments/abc", "1.1.1.1", null); // limite de cancelamentos = 1
        var req = new MockHttpServletRequest("DELETE", "/api/public/appointments/abc");
        req.setRemoteAddr("1.1.1.1");
        var res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());

        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(res.getHeader("Retry-After"))).isPositive();
        assertThat(res.getContentAsString()).contains("429");
    }

    @Test
    void categoriasTemLimitesIndependentes() throws Exception {
        var f = filter(false);
        // esgota o agendamento...
        call(f, "POST", "/api/public/c/appointments", "1.1.1.1", null);
        call(f, "POST", "/api/public/c/appointments", "1.1.1.1", null);
        assertThat(call(f, "POST", "/api/public/c/appointments", "1.1.1.1", null)).isEqualTo(429);
        // ...mas consultar horários e fazer login continuam liberados
        assertThat(call(f, "GET", "/api/public/c/services", "1.1.1.1", null)).isEqualTo(200);
        assertThat(call(f, "POST", "/api/auth/login", "1.1.1.1", null)).isEqualTo(200);
    }

    @Test
    void limitaTentativasDeLogin() throws Exception {
        var f = filter(false);
        call(f, "POST", "/api/auth/login", "1.1.1.1", null);
        call(f, "POST", "/api/auth/login", "1.1.1.1", null);

        assertThat(call(f, "POST", "/api/auth/login", "1.1.1.1", null)).isEqualTo(429);
    }

    @Test
    void naoAfetaRotasDoPainel() throws Exception {
        var f = filter(false);
        for (int i = 0; i < 20; i++) {
            assertThat(call(f, "GET", "/api/services", "1.1.1.1", null)).isEqualTo(200);
        }
    }

    @Test
    void xForwardedForSoEConsideradoQuandoConfiado() throws Exception {
        String path = "/api/public/c/appointments";

        // sem confiar: trocar o header não burla o limite
        var untrusting = filter(false);
        call(untrusting, "POST", path, "1.1.1.1", "9.9.9.1");
        call(untrusting, "POST", path, "1.1.1.1", "9.9.9.2");
        assertThat(call(untrusting, "POST", path, "1.1.1.1", "9.9.9.3")).isEqualTo(429);

        // confiando no proxy: usa o último IP da cadeia (o que o proxy acrescentou)
        var trusting = filter(true);
        call(trusting, "POST", path, "10.0.0.1", "forjado-1, 7.7.7.7");
        call(trusting, "POST", path, "10.0.0.1", "forjado-2, 7.7.7.7");
        assertThat(call(trusting, "POST", path, "10.0.0.1", "forjado-3, 7.7.7.7")).isEqualTo(429);
        assertThat(call(trusting, "POST", path, "10.0.0.1", "forjado-3, 8.8.8.8")).isEqualTo(200);
    }
}
