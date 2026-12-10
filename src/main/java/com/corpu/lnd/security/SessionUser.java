package com.corpu.lnd.security;

import com.corpu.lnd.entity.Role;

public record SessionUser(String nip, Role role) {
}