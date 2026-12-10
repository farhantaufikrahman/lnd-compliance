package com.corpu.lnd.service;

import com.corpu.lnd.dto.ActiveUsersResponse;
import com.corpu.lnd.dto.ComplianceSummaryResponse;
import com.corpu.lnd.dto.HomeResponse;
import com.corpu.lnd.entity.Employee;
import com.corpu.lnd.entity.Role;
import com.corpu.lnd.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class HomeService {

    private static final ZoneId JAKARTA = ZoneId.of("Asia/Jakarta");

    private final ProfileService profileService;
    private final ComplianceService complianceService;
    private final MetricsService metricsService;

    public HomeResponse getHome(SessionUser user) {
        Employee employee = profileService.findCurrentEmployee(user);
        ComplianceSummaryResponse compliance = complianceService.getOwnSummary(employee);
        ActiveUsersResponse activeUsers = metricsService.getActiveUsers();

        ActiveUsersResponse detail = user.role() == Role.LEARNING_ADMIN ? activeUsers : null;

        return new HomeResponse(greeting() + ", " + employee.getName(), employee.getNip(),
                employee.getName(), employee.getRole(), compliance.overview(),
                activeUsers.activeUsers(), detail);
    }

    private String greeting() {
        int hour = LocalTime.now(JAKARTA).getHour();
        if (hour < 11) return "Selamat pagi";
        if (hour < 15) return "Selamat siang";
        if (hour < 18) return "Selamat sore";
        return "Selamat malam";
    }
}