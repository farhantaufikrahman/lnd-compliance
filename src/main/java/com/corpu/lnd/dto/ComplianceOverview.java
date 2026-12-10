package com.corpu.lnd.dto;

public record ComplianceOverview(ComplianceStatus status, int totalMandatory,
                                 int completed, int expired, int pending) {
}