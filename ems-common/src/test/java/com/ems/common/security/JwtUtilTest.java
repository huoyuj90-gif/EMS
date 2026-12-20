package com.ems.common.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String SECRET = "ems-dev-secret-key-should-be-long-enough-32bytes";

    private final JwtUtil jwtUtil = new JwtUtil(SECRET, Duration.ofHours(12));

    @Test
    void issueAndParseShouldBeReversible() {
        LoginUser user = new LoginUser(7L, "tech01", Role.TECHNICIAN, 2L, false);

        String token = jwtUtil.issue(user);
        LoginUser parsed = jwtUtil.parse(token);

        assertThat(parsed.userId()).isEqualTo(7L);
        assertThat(parsed.username()).isEqualTo("tech01");
        assertThat(parsed.role()).isEqualTo(Role.TECHNICIAN);
        assertThat(parsed.deptId()).isEqualTo(2L);
        assertThat(parsed.supervisor()).isFalse();
    }

    @Test
    void supervisorFlagShouldSurviveRoundTrip() {
        LoginUser user = new LoginUser(5L, "sup01", Role.OPERATOR, 1L, true);

        LoginUser parsed = jwtUtil.parse(jwtUtil.issue(user));

        assertThat(parsed.supervisor()).isTrue();
        assertThat(parsed.hasGlobalDataScope()).isFalse();
    }

    @Test
    void tokenSignedByAnotherSecretShouldBeRejectedAs401() {
        JwtUtil other = new JwtUtil("another-secret-key-with-enough-length-123456", Duration.ofHours(12));
        String token = other.issue(new LoginUser(1L, "admin", Role.ADMIN, null, false));

        assertThatThrownBy(() -> jwtUtil.parse(token))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED.getCode());
    }

    @Test
    void expiredTokenShouldBeRejectedAs401() {
        JwtUtil expired = new JwtUtil(SECRET, Duration.ofSeconds(-60));
        String token = expired.issue(new LoginUser(1L, "admin", Role.ADMIN, null, false));

        assertThatThrownBy(() -> jwtUtil.parse(token))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("过期");
    }

    @Test
    void malformedTokenShouldBeRejectedAs401() {
        assertThatThrownBy(() -> jwtUtil.parse("not-a-jwt"))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED.getCode());
    }

    @Test
    void shortSecretShouldFailFast() {
        assertThatThrownBy(() -> new JwtUtil("too-short", Duration.ofHours(12)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
