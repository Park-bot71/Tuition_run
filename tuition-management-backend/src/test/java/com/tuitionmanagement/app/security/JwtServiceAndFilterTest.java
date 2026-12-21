package com.tuitionmanagement.app.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.RoleName;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtServiceAndFilterTest {

    private static final String STRONG_SECRET = "unit-test-jwt-secret-key-with-more-than-32-bytes!";

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsWeakOrDefaultSecret() {
        ObjectMapper mapper = new ObjectMapper();
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThatThrownBy(() -> new JwtService(mapper, "change-me-in-production", 60, prodEnv))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(mapper, "too-short", 60, prodEnv))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void generatesAndValidatesTokenForEnabledUser() {
        JwtService jwtService = new JwtService(new ObjectMapper(), STRONG_SECRET, 60, new MockEnvironment());
        AppUserDetails user = buildUser("student@example.com", RoleName.STUDENT, true);

        String token = jwtService.generateToken(user);

        assertThat(jwtService.extractUsername(token)).isEqualTo("student@example.com");
        assertThat(jwtService.isTokenValid(token, user)).isTrue();
    }

    @Test
    void rejectsTamperedPayloadAndNoneAlgorithm() {
        JwtService jwtService = new JwtService(new ObjectMapper(), STRONG_SECRET, 60, new MockEnvironment());
        AppUserDetails user = buildUser("teacher@example.com", RoleName.TEACHER, true);
        String token = jwtService.generateToken(user);

        String[] parts = token.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin@example.com\",\"exp\":9999999999}".getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> jwtService.extractUsername(tampered))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jwtService.isTokenValid(tampered, user)).isFalse();

        String noneHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String noneToken = noneHeader + "." + parts[1] + ".";
        assertThat(jwtService.isTokenValid(noneToken, user)).isFalse();
    }

    @Test
    void filterRejectsDisabledUserEvenWithValidJwt() throws Exception {
        JwtService jwtService = new JwtService(new ObjectMapper(), STRONG_SECRET, 60, new MockEnvironment());
        AppUserDetails enabledUser = buildUser("disabled@example.com", RoleName.STUDENT, true);
        AppUserDetails disabledUser = buildUser("disabled@example.com", RoleName.STUDENT, false);

        String validToken = jwtService.generateToken(enabledUser);

        AppUserDetailsService userDetailsService = mock(AppUserDetailsService.class);
        when(userDetailsService.loadUserByUsername("disabled@example.com")).thenReturn(disabledUser);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, userDetailsService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + validToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilterInternal(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(jwtService.isTokenValid(validToken, disabledUser)).isFalse();
    }

    private AppUserDetails buildUser(String email, RoleName role, boolean enabled) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setEmail(email);
        user.setFullName("Test User");
        user.setPasswordHash("hashed");
        user.setRole(role);
        user.setEnabled(enabled);
        return new AppUserDetails(user);
    }
}
