package com.procureflow.auth;

import com.procureflow.common.*;
import com.procureflow.security.AuthUser;
import com.procureflow.security.Role;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService service;

    @GetMapping("/me")
    public ApiResponse<AuthDtos.UserView> me(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(service.get(me.id()));
    }

    @PutMapping("/me")
    public ApiResponse<AuthDtos.UserView> updateMe(@AuthenticationPrincipal AuthUser me,
                                                   @Valid @RequestBody AuthDtos.UpdateProfile req) {
        return ApiResponse.ok(service.rename(me.id(), req.fullName()));
    }

    @PostMapping("/me/password")
    public ApiResponse<Void> password(@AuthenticationPrincipal AuthUser me,
                                      @Valid @RequestBody AuthDtos.ChangePassword req) {
        service.changePassword(me.id(), req);
        return ApiResponse.ok(null);
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<PageResponse<AuthDtos.UserView>> list(@RequestParam(defaultValue = "") String q, Pageable p) {
        return ApiResponse.ok(service.search(q, p));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthDtos.UserView> create(@Valid @RequestBody AuthDtos.CreateUser req) {
        return ApiResponse.ok(service.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<AuthDtos.UserView> update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                                 @Valid @RequestBody AuthDtos.UpdateUser req) {
        if (me.id().equals(id) && (req.status() != User.Status.ACTIVE || !req.roles().contains(Role.SUPER_ADMIN))) {
            throw ApiException.badRequest("You cannot remove your own administrator access");
        }
        return ApiResponse.ok(service.update(me.id(), id, req));
    }
}
