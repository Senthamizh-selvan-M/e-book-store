package com.ebookstore.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ebookstore.config.AppProperties;
import com.ebookstore.enums.RoleName;
import com.ebookstore.entity.User;
import com.ebookstore.testsupport.TestData;
import io.jsonwebtoken.JwtException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private final Clock clock = Clock.systemUTC();
    private final JwtService service = new JwtService(TestData.props(), clock);

    @Test
    void tokenRoundTripKeepsIdentityAndRoles() {
        User user = TestData.user("a@b.com", RoleName.CUSTOMER);
        AuthenticatedUser parsed = service.parse(service.generateToken(user));
        assertThat(parsed.id()).isEqualTo(user.getId());
        assertThat(parsed.email()).isEqualTo("a@b.com");
        assertThat(parsed.roles()).containsExactly("CUSTOMER");
        assertThat(parsed.isAdmin()).isFalse();
        assertThat(service.expiresInSeconds()).isEqualTo(3600);
    }

    @Test
    void adminRoleIsRecognised() {
        User admin = TestData.user("admin@b.com", RoleName.ADMIN);
        assertThat(service.parse(service.generateToken(admin)).isAdmin()).isTrue();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = service.generateToken(TestData.user("a@b.com", RoleName.CUSTOMER));
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        assertThatThrownBy(() -> service.parse(tampered)).isInstanceOf(JwtException.class);
    }

    @Test
    void garbageTokenIsRejected() {
        assertThatThrownBy(() -> service.parse("abc.def.ghi")).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithOtherSecretIsRejected() {
        AppProperties p = TestData.props();
        AppProperties other = new AppProperties(
                new AppProperties.Jwt("another-secret-another-secret-another-123456", 60, "ebookstore-backend"),
                p.cors(), p.rewards(), p.pricing(), p.orders(), p.seed());
        String foreign = new JwtService(other, clock).generateToken(TestData.user("a@b.com", RoleName.CUSTOMER));
        assertThatThrownBy(() -> service.parse(foreign)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofHours(3)), ZoneOffset.UTC);
        String old = new JwtService(TestData.props(), past).generateToken(TestData.user("a@b.com", RoleName.CUSTOMER));
        assertThatThrownBy(() -> service.parse(old)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRefused() {
        AppProperties p = TestData.props();
        AppProperties weak = new AppProperties(new AppProperties.Jwt("short", 60, "x"),
                p.cors(), p.rewards(), p.pricing(), p.orders(), p.seed());
        assertThatThrownBy(() -> new JwtService(weak, clock)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingSecretGeneratesRandomKey() {
        AppProperties p = TestData.props();
        AppProperties none = new AppProperties(new AppProperties.Jwt("", 60, "ebookstore-backend"),
                p.cors(), p.rewards(), p.pricing(), p.orders(), p.seed());
        JwtService random = new JwtService(none, clock);
        User u = TestData.user("a@b.com", RoleName.CUSTOMER);
        assertThat(random.parse(random.generateToken(u)).id()).isEqualTo(u.getId());
        assertThatThrownBy(() -> service.parse(random.generateToken(u))).isInstanceOf(JwtException.class);
        assertThat(List.of(BigDecimal.ONE)).hasSize(1);
    }
}
