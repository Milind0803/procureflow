package com.procureflow.notification;

import com.procureflow.auth.User;
import com.procureflow.auth.UserRepository;
import com.procureflow.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {
    private final NotificationRepository repository;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public void notifyUser(Long userId, String title, String message) {
        if (userId != null) users.findById(userId).ifPresent(u -> deliver(u, title, message));
    }

    public void notifyRole(Role role, String title, String message) {
        users.findActiveByRole(role).forEach(u -> deliver(u, title, message));
    }

    private void deliver(User u, String title, String message) {
        Notification n = new Notification();
        n.setUserId(u.getId());
        n.setTitle(title);
        n.setMessage(message.length() > 500 ? message.substring(0, 500) : message);
        repository.save(n);
        events.publishEvent(new EmailRequested(u.getEmail(), title, message));
    }
}
