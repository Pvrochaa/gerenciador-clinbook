package com.clinicbook.security;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.Role;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static JwtService serviceWith(String secret, long minutes) {
        return new JwtService(new AppProperties("http://x", new AppProperties.Jwt(secret, minutes), null, null, null, null));
    }

    @Test
    void geraEValidaToken() {
        JwtService jwt = serviceWith("a".repeat(40), 5);
        AuthUser user = new AuthUser(UUID.randomUUID(), UUID.randomUUID(), Role.OWNER);

        assertThat(jwt.parse(jwt.generate(user))).isEqualTo(user);
    }

    @Test
    void rejeitaTokenAssinadoComOutraChave() {
        AuthUser user = new AuthUser(UUID.randomUUID(), UUID.randomUUID(), Role.ATTENDANT);
        String token = serviceWith("a".repeat(40), 5).generate(user);

        assertThatThrownBy(() -> serviceWith("b".repeat(40), 5).parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejeitaTokenExpirado() {
        JwtService jwt = serviceWith("a".repeat(40), -1);
        String token = jwt.generate(new AuthUser(UUID.randomUUID(), UUID.randomUUID(), Role.OWNER));

        assertThatThrownBy(() -> jwt.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void recusaSegredoCurto() {
        assertThatThrownBy(() -> serviceWith("curto", 5)).isInstanceOf(IllegalStateException.class);
    }
}
