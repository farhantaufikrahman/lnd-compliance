package com.corpu.lnd.service;

import com.corpu.lnd.dto.ActiveUsersResponse;
import com.corpu.lnd.security.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class MetricsService {

    private final SessionService sessionService;

    public ActiveUsersResponse getActiveUsers() {
        return new ActiveUsersResponse(sessionService.countActiveUsers(),
                sessionService.ttl().toMinutes(), Instant.now());
    }
}