package com.corpu.lnd.controller;

import com.corpu.lnd.dto.ActiveUsersResponse;
import com.corpu.lnd.service.MetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MetricsController {

    private final MetricsService metricsService;

    @PreAuthorize("hasRole('LEARNING_ADMIN')")
    @GetMapping("/api/metrics/logged-in-users")
    public ActiveUsersResponse getLoggedInUsers() {
        return metricsService.getActiveUsers();
    }
}