package com.corpu.lnd.dto;

import java.time.Instant;

public record ActiveUsersResponse(long activeUsers, long windowMinutes, Instant retrievedAt) {
}