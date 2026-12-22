package com.procureflow.auth;

import com.procureflow.security.Role;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.Set;

public final class AuthDtos {
    private AuthDtos() {}

    /** At least 10 characters with a letter and a digit. BCrypt ignores input beyond 72 bytes. */
    static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{10,72}$";
    static final String PASSWORD_MESSAGE = "10-72 characters with at least one letter and one digit";

    public record Register(@NotBlank @Email @Size(max = 160) String email,
                           @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String password,
                           @NotBlank @Size(max = 120) String fullName,
                           @NotNull Role role) {}

    public record Login(@NotBlank @Email String email, @NotBlank @Size(max = 72) String password) {}

    public record Forgot(@NotBlank @Email String email) {}

    public record Reset(@NotBlank String token,
                        @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String password) {}

    public record ChangePassword(@NotBlank String currentPassword,
                                 @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String newPassword) {}

    public record UpdateProfile(@NotBlank @Size(max = 120) String fullName) {}

    public record CreateUser(@NotBlank @Email String email,
                             @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MESSAGE) String password,
                             @NotBlank String fullName,
                             @NotEmpty Set<Role> roles) {}

    public record UpdateUser(@NotNull User.Status status, @NotEmpty Set<Role> roles) {}

    public record UserView(Long id, String email, String fullName, User.Status status, Set<Role> roles,
                           Instant createdAt) {
        static UserView from(User u) {
            return new UserView(u.getId(), u.getEmail(), u.getFullName(), u.getStatus(), u.roleSet(), u.getCreatedAt());
        }
    }

    public record Session(String accessToken, UserView user) {}

    /** Service result: the refresh token goes into a cookie and never into the JSON body. */
    record Tokens(Session session, String refreshToken) {}
}
