package com.procureflow.security;

import java.util.Arrays;
import java.util.Set;

/** The authenticated principal available in controllers. */
public record AuthUser(Long id, String email, Set<Role> roles) {
    public boolean has(Role... any) {
        return Arrays.stream(any).anyMatch(roles::contains);
    }

    /** True for an account whose only business role is SUPPLIER. */
    public boolean isSupplier() {
        return roles.contains(Role.SUPPLIER);
    }
}
