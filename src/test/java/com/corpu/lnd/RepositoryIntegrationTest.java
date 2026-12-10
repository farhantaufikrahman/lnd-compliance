package com.corpu.lnd;

import com.corpu.lnd.repository.CourseRepository;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.repository.EnrollmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class RepositoryIntegrationTest {

    @Autowired EmployeeRepository employeeRepository;
    @Autowired CourseRepository courseRepository;
    @Autowired EnrollmentRepository enrollmentRepository;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void seederAndCustomQueriesWork() {
        assertEquals(4, employeeRepository.count());
        assertEquals(1, courseRepository.findByMandatoryTrue().size());

        String hash = employeeRepository.findByNip("ADM001").orElseThrow().getPasswordHash();
        assertNotEquals("Password123!", hash);
        assertTrue(passwordEncoder.matches("Password123!", hash));

        var emp003 = employeeRepository.findByNip("EMP003").orElseThrow();
        var apuPpt = courseRepository.findByCode("APU-PPT-2026").orElseThrow();
        assertFalse(enrollmentRepository.existsActive(emp003.getId(), apuPpt.getId(), LocalDateTime.now()));
        assertTrue(enrollmentRepository.existsActive(emp003.getId(), apuPpt.getId(),
                LocalDateTime.now().minusMonths(6)));

        var list = enrollmentRepository.findAllByEmployeeNipWithCourse("EMP003");
        assertEquals("APU-PPT-2026", list.get(0).getCourse().getCode());
        var full = enrollmentRepository.findWithEmployeeAndCourseById(list.get(0).getId()).orElseThrow();
        assertEquals("EMP003", full.getEmployee().getNip());
    }
}