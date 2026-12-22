package com.procureflow.notification;

import com.procureflow.common.ApiException;
import com.procureflow.common.ApiResponse;
import com.procureflow.security.AuthUser;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationRepository repository;

    @GetMapping
    public ApiResponse<List<Notification>> mine(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(repository.findTop20ByUserIdOrderByIdDesc(me.id()));
    }

    @PostMapping("/{id}/read")
    @Transactional
    public ApiResponse<Void> read(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        Notification n = repository.findById(id).filter(x -> x.getUserId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Notification"));
        n.setRead(true);
        return ApiResponse.ok(null);
    }
}
