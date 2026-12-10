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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    @Mock EmployeeRepository employeeRepository;
    @Mock CourseRepository courseRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock AuditService auditService;
    @InjectMocks EnrollmentService enrollmentService;

    private static final SessionUser EMP001 = new SessionUser("EMP001", Role.EMPLOYEE);
    private static final SessionUser ADMIN = new SessionUser("ADM001", Role.LEARNING_ADMIN);

    // ---------- submit-score ----------

    @Test
    void submitScore_atOrAbovePassingScore_completesAndComputesExpiry() {
        Enrollment enrollment = enrollment(10L, "EMP001", EnrollmentStatus.ASSIGNED);
        when(enrollmentRepository.findWithEmployeeAndCourseById(10L)).thenReturn(Optional.of(enrollment));

        EnrollmentResponse result = enrollmentService.submitScore(10L, new SubmitScoreRequest(85), EMP001);

        assertEquals(EnrollmentStatus.COMPLETED, result.status());
        assertEquals(85, result.score());
        assertNotNull(result.completedAt());
        assertEquals(result.completedAt().plusMonths(12), result.expiredAt());
        verify(auditService).record("Enrollment", "10", "SCORE_SUBMITTED", "EMP001",
                "status=ASSIGNED,score=null", "status=COMPLETED,score=85");
    }

    @Test
    void submitScore_exactlyPassingScore_isCompleted() {
        Enrollment enrollment = enrollment(10L, "EMP001", EnrollmentStatus.ASSIGNED);
        when(enrollmentRepository.findWithEmployeeAndCourseById(10L)).thenReturn(Optional.of(enrollment));

        EnrollmentResponse result = enrollmentService.submitScore(10L, new SubmitScoreRequest(80), EMP001);

        assertEquals(EnrollmentStatus.COMPLETED, result.status());
    }

    @Test
    void submitScore_belowPassingScore_staysInProgressWithoutExpiry() {
        Enrollment enrollment = enrollment(10L, "EMP001", EnrollmentStatus.ASSIGNED);
        when(enrollmentRepository.findWithEmployeeAndCourseById(10L)).thenReturn(Optional.of(enrollment));

        EnrollmentResponse result = enrollmentService.submitScore(10L, new SubmitScoreRequest(79), EMP001);

        assertEquals(EnrollmentStatus.IN_PROGRESS, result.status());
        assertEquals(79, result.score());
        assertNull(result.completedAt());
        assertNull(result.expiredAt());
    }

    @Test
    void submitScore_byNonOwner_isForbiddenAndNotAudited() {
        Enrollment enrollment = enrollment(10L, "EMP001", EnrollmentStatus.ASSIGNED);
        when(enrollmentRepository.findWithEmployeeAndCourseById(10L)).thenReturn(Optional.of(enrollment));

        ApiException ex = assertThrows(ApiException.class, () -> enrollmentService.submitScore(
                10L, new SubmitScoreRequest(90), new SessionUser("EMP002", Role.EMPLOYEE)));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals(EnrollmentStatus.ASSIGNED, enrollment.getStatus());
        verifyNoInteractions(auditService);
    }

    @Test
    void submitScore_whenAlreadyCompleted_isConflict() {
        Enrollment enrollment = enrollment(10L, "EMP001", EnrollmentStatus.COMPLETED);
        when(enrollmentRepository.findWithEmployeeAndCourseById(10L)).thenReturn(Optional.of(enrollment));

        ApiException ex = assertThrows(ApiException.class,
                () -> enrollmentService.submitScore(10L, new SubmitScoreRequest(95), EMP001));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verifyNoInteractions(auditService);
    }

    // ---------- enroll ----------

    @Test
    void enroll_createsAssignedEnrollmentAndAudits() {
        Employee employee = employee(1L, "EMP001");
        Course course = course();
        when(employeeRepository.findByNip("EMP001")).thenReturn(Optional.of(employee));
        when(courseRepository.findByCode("APU-PPT-2026")).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsActive(eq(1L), eq(100L), any())).thenReturn(false);
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> {
            Enrollment saved = invocation.getArgument(0);
            saved.setId(55L);
            return saved;
        });

        EnrollmentResponse result = enrollmentService.enroll(new EnrollRequest("EMP001", "APU-PPT-2026"), ADMIN);

        assertEquals(55L, result.id());
        assertEquals(EnrollmentStatus.ASSIGNED, result.status());
        verify(auditService).record(eq("Enrollment"), eq("55"), eq("ENROLL_CREATED"), eq("ADM001"),
                isNull(), contains("status=ASSIGNED"));
    }

    @Test
    void enroll_whenActiveEnrollmentExists_isConflict() {
        when(employeeRepository.findByNip("EMP001")).thenReturn(Optional.of(employee(1L, "EMP001")));
        when(courseRepository.findByCode("APU-PPT-2026")).thenReturn(Optional.of(course()));
        when(enrollmentRepository.existsActive(eq(1L), eq(100L), any())).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> enrollmentService.enroll(new EnrollRequest("EMP001", "APU-PPT-2026"), ADMIN));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void enroll_unknownCourse_isNotFound() {
        when(employeeRepository.findByNip("EMP001")).thenReturn(Optional.of(employee(1L, "EMP001")));
        when(courseRepository.findByCode("NOPE")).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> enrollmentService.enroll(new EnrollRequest("EMP001", "NOPE"), ADMIN));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    // ---------- helpers ----------

    private static Employee employee(Long id, String nip) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setNip(nip);
        employee.setName("Test " + nip);
        employee.setRole(Role.EMPLOYEE);
        return employee;
    }

    private static Course course() {
        Course course = new Course();
        course.setId(100L);
        course.setCode("APU-PPT-2026");
        course.setTitle("APU PPT");
        course.setMandatory(true);
        course.setPassingScore(80);
        course.setValidityMonths(12);
        return course;
    }

    private static Enrollment enrollment(Long id, String ownerNip, EnrollmentStatus status) {
        Enrollment enrollment = new Enrollment();
        enrollment.setId(id);
        enrollment.setEmployee(employee(1L, ownerNip));
        enrollment.setCourse(course());
        enrollment.setStatus(status);
        return enrollment;
    }
}