package com.corpu.lnd.dto;

import com.corpu.lnd.entity.Role;

public record LoginResponse(String token, String tokenType, long expiresInSeconds,
                            String nip, String name, Role role) {
}