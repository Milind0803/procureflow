package com.procureflow.auth;

import com.procureflow.common.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuthService auth;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public AuthDtos.UserView get(Long id) {
        return AuthDtos.UserView.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuthDtos.UserView> search(String q, Pageable p) {
        return PageResponse.of(users.findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(q, q, p),
                AuthDtos.UserView::from);
    }

    public AuthDtos.UserView rename(Long id, String name) {
        User u = find(id);
        u.setFullName(name.trim());
        return AuthDtos.UserView.from(u);
    }

    public void changePassword(Long id, AuthDtos.ChangePassword req) {
        User u = find(id);
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        u.setPasswordHash(encoder.encode(req.newPassword()));
        refreshTokens.revokeAllForUser(id);
    }

    public AuthDtos.UserView create(AuthDtos.CreateUser req) {
        return AuthDtos.UserView.from(auth.createUser(req.email(), req.password(), req.fullName(), req.roles()));
    }

    public AuthDtos.UserView update(Long actor, Long id, AuthDtos.UpdateUser req) {
        User u = find(id);
        u.setStatus(req.status());
        u.getRoles().clear();
        req.roles().forEach(r -> u.getRoles().add(roles.findByName(r).orElseThrow()));
        if (req.status() != User.Status.ACTIVE) refreshTokens.revokeAllForUser(id);
        audit.record(actor, "USER_UPDATED", "USER", id, req.status() + " " + req.roles());
        return AuthDtos.UserView.from(u);
    }

    private User find(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }
}
