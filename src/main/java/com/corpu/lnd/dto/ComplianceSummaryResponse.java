package com.corpu.lnd.dto;

import java.util.List;

public record ComplianceSummaryResponse(String nip, String name, ComplianceOverview overview,
                                        List<ComplianceItem> items) {
}