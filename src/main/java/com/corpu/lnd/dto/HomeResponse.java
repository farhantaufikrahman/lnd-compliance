package com.corpu.lnd.dto;

import com.corpu.lnd.entity.Role;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record HomeResponse(String greeting, String nip, String name, Role role,
                           ComplianceOverview compliance, long activeUsers,
                           ActiveUsersResponse activeUsersDetail) {
}