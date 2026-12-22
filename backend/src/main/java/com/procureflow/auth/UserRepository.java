package com.procureflow.auth;

import com.procureflow.security.Role;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Page<User> findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(String email, String name, Pageable p);

    @Query("select u from User u join u.roles r where r.name = :role and u.status = :status")
    List<User> findByRoleAndStatus(Role role, User.Status status);

    default List<User> findActiveByRole(Role role) {
        return findByRoleAndStatus(role, User.Status.ACTIVE);
    }
}
