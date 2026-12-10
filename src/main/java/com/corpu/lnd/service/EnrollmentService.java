package com.corpu.lnd.service;

import com.corpu.lnd.dto.EnrollRequest;
import com.corpu.lnd.dto.EnrollmentResponse;
import com.corpu.lnd.dto.SubmitScoreRequest;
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

@Service
@RequiredArgsConstructor
public class EnrollmentService {

    private static final String AUDIT_ENTITY = "Enrollment";

    private final EmployeeRepository employeeRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AuditService auditService;

    @Transactional
    public EnrollmentResponse enroll(EnrollRequest request, SessionUser admin) {
        Employee employee = employeeRepository.findByNip(request.employeeNip())
                .orElseThrow(() -> ApiException.notFound("Employee not found: " + request.employeeNip()));
        Course course = courseRepository.findByCode(request.courseCode())
                .orElseThrow(() -> ApiException.notFound("Course not found: " + request.courseCode()));

        if (enrollmentRepository.existsActive(employee.getId(), course.getId(), LocalDateTime.now())) {
            throw ApiException.conflict("Employee " + employee.getNip()
                    + " already has an active enrollment for course " + course.getCode());
        }

        Enrollment enrollment = new Enrollment();
        enrollment.setEmployee(employee);
        enrollment.setCourse(course);
        enrollment.setStatus(EnrollmentStatus.ASSIGNED);
        Enrollment saved = enrollmentRepository.save(enrollment);

        auditService.record(AUDIT_ENTITY, String.valueOf(saved.getId()), "ENROLL_CREATED", admin.nip(),
                null, "employee=" + employee.getNip() + ",course=" + course.getCode() + ",status=ASSIGNED");

        return EnrollmentResponse.from(saved);
    }

    @Transactional
    public EnrollmentResponse submitScore(Long enrollmentId, SubmitScoreRequest request, SessionUser caller) {
        Enrollment enrollment = enrollmentRepository.findWithEmployeeAndCourseById(enrollmentId)
                .orElseThrow(() -> ApiException.notFound("Enrollment not found: " + enrollmentId));

        if (caller.role() != Role.EMPLOYEE || !enrollment.getEmployee().getNip().equals(caller.nip())) {
            throw ApiException.forbidden("You can only submit scores for your own enrollment");
        }
        if (enrollment.getStatus() == EnrollmentStatus.COMPLETED
                || enrollment.getStatus() == EnrollmentStatus.EXPIRED) {
            throw ApiException.conflict("Enrollment is already " + enrollment.getStatus()
                    + " and cannot accept a new score");
        }

        String before = summarize(enrollment);
        int score = request.score();
        Course course = enrollment.getCourse();

        enrollment.setScore(score);
        if (score >= course.getPassingScore()) {
            LocalDateTime now = LocalDateTime.now();
            enrollment.setStatus(EnrollmentStatus.COMPLETED);
            enrollment.setCompletedAt(now);
            enrollment.setExpiredAt(now.plusMonths(course.getValidityMonths()));
        } else {
            enrollment.setStatus(EnrollmentStatus.IN_PROGRESS);
        }

        auditService.record(AUDIT_ENTITY, String.valueOf(enrollment.getId()), "SCORE_SUBMITTED",
                caller.nip(), before, summarize(enrollment));

        return EnrollmentResponse.from(enrollment);
    }

    private String summarize(Enrollment enrollment) {
        return "status=" + enrollment.getStatus() + ",score=" + enrollment.getScore();
    }
}