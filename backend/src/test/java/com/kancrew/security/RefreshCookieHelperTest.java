package com.kancrew.security;

import com.kancrew.config.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshCookieHelperTest {

    @Test
    void buildsHttpOnlySameSiteLaxCookieAndClearsOnLogout() {
        JwtProperties props = new JwtProperties();
        props.setRefreshExpirationMs(604_800_000L);
        props.setCookieSecure(true);
        props.setCookieSameSite("Lax");
        props.setCookiePath("/api/v1/auth");

        RefreshCookieHelper helper = new RefreshCookieHelper(props);
        ResponseCookie setCookie = helper.buildRefreshCookie("secret-refresh-token");

        assertThat(setCookie.getName()).isEqualTo("kancrew_refresh_token");
        assertThat(setCookie.isHttpOnly()).isTrue();
        assertThat(setCookie.isSecure()).isTrue();
        assertThat(setCookie.getSameSite()).isEqualTo("Lax");
        assertThat(setCookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(setCookie.getMaxAge().getSeconds()).isEqualTo(604_800L);

        ResponseCookie cleared = helper.clearRefreshCookie();
        assertThat(cleared.getMaxAge().isZero()).isTrue();
        assertThat(cleared.getValue()).isEmpty();
        assertThat(cleared.isHttpOnly()).isTrue();
    }
}
