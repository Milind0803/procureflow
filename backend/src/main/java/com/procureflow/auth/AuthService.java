package com.procureflow.auth;

import com.procureflow.common.ApiException;
import com.procureflow.common.AppProperties;
import com.procureflow.common.AuditService;
import com.procureflow.notification.EmailRequested;
import com.procureflow.security.AttemptStore;
import com.procureflow.security.JwtService;
import com.procureflow.security.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK_WINDOW = Duration.ofMinutes(15);
    private static final Set<Role> SELF_SERVICE = Set.of(Role.EMPLOYEE, Role.SUPPLIER);

    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AttemptStore attempts;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final AppProperties props;

    @Transactional
    public AuthDtos.UserView register(AuthDtos.Register req) {
        // Privileged roles can never be self-assigned.
        if (!SELF_SERVICE.contains(req.role())) throw ApiException.forbidden("You can register only as EMPLOYEE or SUPPLIER");
        return AuthDtos.UserView.from(createUser(req.email(), req.password(), req.fullName(), Set.of(req.role())));
    }

    @Transactional
    public User createUser(String email, String password, String fullName, Set<Role> wanted) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(normalized)) throw ApiException.conflict("An account with this email already exists");
        User u = new User();
        u.setEmail(normalized);
        u.setPasswordHash(encoder.encode(password));
        u.setFullName(fullName.trim());
        wanted.forEach(r -> u.getRoles().add(roles.findByName(r).orElseThrow()));
        users.save(u);
        audit.record(u.getId(), "USER_CREATED", "USER", u.getId(), wanted.toString());
        return u;
    }

    @Transactional
    AuthDtos.Tokens login(AuthDtos.Login req, String ip) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String key = "login:" + email + ":" + ip;
        if (attempts.current(key) >= MAX_FAILURES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LOCKED", "Too many failed attempts. Try again in 15 minutes.");
        }
        User user = users.findByEmail(email).orElse(null);
        if (user == null || !encoder.matches(req.password(), user.getPasswordHash())) {
            attempts.increment(key, LOCK_WINDOW);
            // Same message for unknown email and wrong password, so accounts cannot be enumerated.
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (user.getStatus() != User.Status.ACTIVE) throw ApiException.forbidden("This account is not active");
        attempts.reset(key);
        return issue(user, UUID.randomUUID().toString());
    }

    /** noRollbackFor keeps the family revocation committed even though the request fails. */
    @Transactional(noRollbackFor = ApiException.class)
    AuthDtos.Tokens refresh(String token) {
        if (token == null) throw ApiException.unauthorized("Session expired");
        RefreshToken stored = refreshTokens.findByTokenHash(Tokens.hash(token))
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (stored.isRevoked()) {
            // A used token came back: assume theft and end every session descended from it.
            refreshTokens.revokeFamily(stored.getFamilyId());
            audit.record(stored.getUserId(), "REFRESH_TOKEN_REUSE", "USER", stored.getUserId(), null);
            throw ApiException.unauthorized("Session expired");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) throw ApiException.unauthorized("Session expired");
        User user = users.findById(stored.getUserId()).orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (user.getStatus() != User.Status.ACTIVE) throw ApiException.unauthorized("This account is not active");
        stored.setRevoked(true);
        return issue(user, stored.getFamilyId());
    }

    @Transactional
    public void logout(String token) {
        if (token == null) return;
        refreshTokens.findByTokenHash(Tokens.hash(token))
                .ifPresent(t -> refreshTokens.revokeFamily(t.getFamilyId()));
    }

    /** Always succeeds from the caller's point of view. */
    @Transactional
    public void forgotPassword(String email) {
        users.findByEmail(email.trim().toLowerCase(Locale.ROOT)).ifPresent(u -> {
            String raw = Tokens.random();
            PasswordResetToken t = new PasswordResetToken();
            t.setUserId(u.getId());
            t.setTokenHash(Tokens.hash(raw));
            t.setExpiresAt(Instant.now().plus(Duration.ofMinutes(30)));
            resetTokens.save(t);
            events.publishEvent(new EmailRequested(u.getEmail(), "Reset your ProcureFlow password",
                    "Open this link within 30 minutes: " + props.frontendUrl() + "/reset-password#token=" + raw));
        });
    }

    @Transactional
    public void resetPassword(AuthDtos.Reset req) {
        PasswordResetToken t = resetTokens.findByTokenHash(Tokens.hash(req.token()))
                .filter(x -> !x.isUsed() && x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("This reset link is invalid or expired"));
        User u = users.findById(t.getUserId()).orElseThrow();
        u.setPasswordHash(encoder.encode(req.password()));
        t.setUsed(true);
        refreshTokens.revokeAllForUser(u.getId());
        audit.record(u.getId(), "PASSWORD_RESET", "USER", u.getId(), null);
    }

    private AuthDtos.Tokens issue(User user, String familyId) {
        String raw = Tokens.random();
        RefreshToken t = new RefreshToken();
        t.setUserId(user.getId());
        t.setTokenHash(Tokens.hash(raw));
        t.setFamilyId(familyId);
        t.setExpiresAt(Instant.now().plus(Duration.ofDays(props.jwt().refreshDays())));
        refreshTokens.save(t);
        return new AuthDtos.Tokens(
                new AuthDtos.Session(jwt.issue(user.getId()), AuthDtos.UserView.from(user)), raw);
    }
}
