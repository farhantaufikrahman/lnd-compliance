package com.corpu.lnd.controller;

import com.corpu.lnd.dto.ComplianceSummaryResponse;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.service.ComplianceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ComplianceController {

    private final ComplianceService complianceService;

    @GetMapping("/api/employees/{nip}/compliance-summary")
    public ComplianceSummaryResponse getComplianceSummary(@PathVariable String nip,
                                                          @AuthenticationPrincipal SessionUser user) {
        return complianceService.getSummary(nip, user);
    }
}