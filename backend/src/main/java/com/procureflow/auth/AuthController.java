package com.procureflow.auth;

import com.procureflow.common.ApiResponse;
import com.procureflow.common.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final String COOKIE = "refresh_token";

    private final AuthService auth;
    private final AppProperties props;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthDtos.UserView> register(@Valid @RequestBody AuthDtos.Register req) {
        return ApiResponse.ok(auth.register(req));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthDtos.Session>> login(@Valid @RequestBody AuthDtos.Login req,
                                                               HttpServletRequest http) {
        return withCookie(auth.login(req, http.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthDtos.Session>> refresh(
            @CookieValue(name = COOKIE, required = false) String token) {
        return withCookie(auth.refresh(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@CookieValue(name = COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).body(ApiResponse.ok(null));
    }

    @PostMapping("/forgot-password")
    public ApiResponse<String> forgot(@Valid @RequestBody AuthDtos.Forgot req) {
        auth.forgotPassword(req.email());
        return ApiResponse.ok("If that account exists, a reset link has been emailed.");
    }

    @PostMapping("/reset-password")
    public ApiResponse<String> reset(@Valid @RequestBody AuthDtos.Reset req) {
        auth.resetPassword(req);
        return ApiResponse.ok("Password updated. Please sign in.");
    }

    private ResponseEntity<ApiResponse<AuthDtos.Session>> withCookie(AuthDtos.Tokens t) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(t.refreshToken(), Duration.ofDays(props.jwt().refreshDays())))
                .body(ApiResponse.ok(t.session()));
    }

    private String cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(props.cookieSecure())
                .sameSite("Strict").path("/api/v1/auth").maxAge(maxAge).build().toString();
    }
}
