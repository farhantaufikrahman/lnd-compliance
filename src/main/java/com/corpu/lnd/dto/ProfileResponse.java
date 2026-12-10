package com.corpu.lnd.dto;

import com.corpu.lnd.entity.Role;

public record ProfileResponse(String nip, String name, String email, String department, Role role,
                              SessionInfo session) {

    public record SessionInfo(boolean active, long expiresInSeconds) {
    }
}