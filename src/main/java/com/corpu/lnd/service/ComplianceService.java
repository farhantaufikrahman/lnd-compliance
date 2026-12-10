package com.corpu.lnd.service;

import com.corpu.lnd.dto.*;
import com.corpu.lnd.entity.*;
import com.corpu.lnd.exception.ApiException;
import com.corpu.lnd.repository.CourseRepository;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.repository.EnrollmentRepository;
import com.corpu.lnd.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ComplianceService {

    private final EmployeeRepository employeeRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    @Transactional(readOnly = true)
    public ComplianceSummaryResponse getSummary(String nip, SessionUser caller) {
      // Cek kepemilikan sebelum cari NIP, agar EMPLOYEE tidak bisa menebak NIP mana yang ada (403 vs 404)  
      if (caller.role() != Role.LEARNING_ADMIN && !caller.nip().equals(nip)) {
            throw ApiException.forbidden("Employees can only view their own compliance summary");
        }
        Employee employee = employeeRepository.findByNip(nip)
                .orElseThrow(() -> ApiException.notFound("Employee not found: " + nip));
        return buildSummary(employee);
    }

    @Transactional(readOnly = true)
    public ComplianceSummaryResponse getOwnSummary(Employee employee) {
        return buildSummary(employee);
    }

    private ComplianceSummaryResponse buildSummary(Employee employee) {
        LocalDateTime now = LocalDateTime.now();

        Map<Long, Enrollment> latestByCourseId = enrollmentRepository
                .findAllByEmployeeNipWithCourse(employee.getNip()).stream()
                .collect(Collectors.toMap(e -> e.getCourse().getId(), Function.identity(),
                        (a, b) -> a.getId() > b.getId() ? a : b));

        List<ComplianceItem> items = courseRepository.findByMandatoryTrue().stream()
                .sorted(Comparator.comparing(Course::getCode))
                .map(course -> toItem(course, latestByCourseId.get(course.getId()), now))
                .toList();

        int total = items.size();
        int completed = count(items, ComplianceItemStatus.COMPLETED);
        int expired = count(items, ComplianceItemStatus.EXPIRED);
        int pending = total - completed - expired;
        ComplianceStatus status = (completed == total) ? ComplianceStatus.COMPLIANT : ComplianceStatus.NON_COMPLIANT;

        return new ComplianceSummaryResponse(employee.getNip(), employee.getName(),
                new ComplianceOverview(status, total, completed, expired, pending), items);
    }

    private ComplianceItem toItem(Course course, Enrollment enrollment, LocalDateTime now) {
        if (enrollment == null) {
            return new ComplianceItem(course.getCode(), course.getTitle(), ComplianceItemStatus.NOT_ASSIGNED,
                    null, null, null, null);
        }
        return new ComplianceItem(course.getCode(), course.getTitle(), resolveStatus(enrollment, now),
                enrollment.getScore(), enrollment.getCompletedAt(), enrollment.getExpiredAt(),
                enrollment.getId());
    }

    private ComplianceItemStatus resolveStatus(Enrollment enrollment, LocalDateTime now) {
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED
                && enrollment.getExpiredAt() != null
                && !enrollment.getExpiredAt().isAfter(now)) {
            return ComplianceItemStatus.EXPIRED;
        }
        return ComplianceItemStatus.valueOf(enrollment.getStatus().name());
    }

    private int count(List<ComplianceItem> items, ComplianceItemStatus status) {
        return (int) items.stream().filter(item -> item.status() == status).count();
    }
}