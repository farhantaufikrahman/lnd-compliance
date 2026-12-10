package com.corpu.lnd;

import com.corpu.lnd.dto.SubmitScoreRequest;
import com.corpu.lnd.entity.*;
import com.corpu.lnd.repository.AuditLogRepository;
import com.corpu.lnd.repository.CourseRepository;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.repository.EnrollmentRepository;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.service.EnrollmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
// Tidak menggunakan @Transactional di level test agar commit/rollback service benar-benar terjadi
class SubmitScoreRollbackTest {

    @Autowired EnrollmentService enrollmentService;
    @Autowired EnrollmentRepository enrollmentRepository;
    @Autowired EmployeeRepository employeeRepository;
    @Autowired CourseRepository courseRepository;

    @MockitoBean AuditLogRepository auditLogRepository;

    @Test
    void whenAuditLogFails_enrollmentChangesAreRolledBack() {
        Enrollment enrollment = new Enrollment();
        enrollment.setEmployee(employeeRepository.findByNip("EMP002").orElseThrow());
        enrollment.setCourse(courseRepository.findByCode("APU-PPT-2026").orElseThrow());
        enrollment.setStatus(EnrollmentStatus.ASSIGNED);
        Long id = enrollmentRepository.save(enrollment).getId();

        when(auditLogRepository.save(any())).thenThrow(new DataIntegrityViolationException("simulated audit failure"));

        assertThrows(DataIntegrityViolationException.class, () -> enrollmentService.submitScore(
                id, new SubmitScoreRequest(95), new SessionUser("EMP002", Role.EMPLOYEE)));

        Enrollment reloaded = enrollmentRepository.findById(id).orElseThrow();
        assertEquals(EnrollmentStatus.ASSIGNED, reloaded.getStatus());
        assertNull(reloaded.getScore());
        assertNull(reloaded.getCompletedAt());
        assertNull(reloaded.getExpiredAt());
    }
}