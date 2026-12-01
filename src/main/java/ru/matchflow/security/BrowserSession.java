package ru.matchflow.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.web.util.WebUtils;
import ru.matchflow.dto.LoginResponse;

import java.time.Duration;

public final class BrowserSession {
    public static final String COOKIE = "matchflow_session";
    public static final String HEADER = "X-MatchFlow-Session";
    private static final DefaultBearerTokenResolver BEARER = new DefaultBearerTokenResolver();

    private BrowserSession() {}

    public static String resolve(HttpServletRequest request) {
        String bearer = BEARER.resolve(request);
        var cookie = WebUtils.getCookie(request, COOKIE);
        return bearer != null ? bearer : cookie == null ? null : cookie.getValue();
    }

    public static boolean rejectsWrite(HttpServletRequest request) {
        // A cross-origin HTML form cannot set this header, and the API does not allow cross-origin fetch.
        return !("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()) || "OPTIONS".equals(request.getMethod()))
                && request.getHeader(HttpHeaders.AUTHORIZATION) == null
                && WebUtils.getCookie(request, COOKIE) != null && !requested(request);
    }

    private static boolean requested(HttpServletRequest request) {
        return "cookie".equals(request.getHeader(HEADER));
    }

    public static LoginResponse deliver(LoginResponse login, HttpServletRequest request, HttpHeaders headers) {
        if (login == null || !requested(request)) {
            return login;
        }
        headers.add(HttpHeaders.SET_COOKIE, cookie(request, login.accessToken(), login.expiresIn()));
        return new LoginResponse(null, "Cookie", login.expiresIn());
    }

    public static String clear(HttpServletRequest request) {
        return cookie(request, "", 0);
    }

    private static String cookie(HttpServletRequest request, String value, long seconds) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(request.isSecure())
                .sameSite("Strict").path("/api").maxAge(Duration.ofSeconds(seconds)).build().toString();
    }
}
