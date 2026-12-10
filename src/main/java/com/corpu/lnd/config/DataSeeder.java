package com.corpu.lnd.config;

import com.corpu.lnd.entity.*;
import com.corpu.lnd.repository.CourseRepository;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final String DEFAULT_PASSWORD = "Password123!";

    private final EmployeeRepository employeeRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (employeeRepository.count() > 0) {
            log.info("Seed data already present, skipping seeder");
            return;
        }

        employee("ADM001", "Admin CorpU", "admin@corpu.co.id", "Learning & Development", Role.LEARNING_ADMIN);
        employee("EMP001", "Budi Santoso", "budi@corpu.co.id", "Treasury", Role.EMPLOYEE);
        employee("EMP002", "Siti Rahayu", "siti@corpu.co.id", "Retail Banking", Role.EMPLOYEE);
        Employee emp003 = employee("EMP003", "Andi Wijaya", "andi@corpu.co.id", "Compliance", Role.EMPLOYEE);

        Course apuPpt = course("APU-PPT-2026", "Anti Pencucian Uang & Pencegahan Pendanaan Terorisme 2026",
                true, 80, 12);
        course("SOFT-COMM-101", "Effective Business Communication", false, 70, 24);

        Enrollment expired = new Enrollment();
        expired.setEmployee(emp003);
        expired.setCourse(apuPpt);
        expired.setStatus(EnrollmentStatus.COMPLETED);
        expired.setScore(90);
        expired.setCompletedAt(LocalDateTime.now().minusMonths(13));
        expired.setExpiredAt(expired.getCompletedAt().plusMonths(apuPpt.getValidityMonths()));
        enrollmentRepository.save(expired);

        log.info("Seeded 4 employees, 2 courses, 1 enrollment");
    }

    private Employee employee(String nip, String name, String email, String department, Role role) {
        Employee e = new Employee();
        e.setNip(nip);
        e.setName(name);
        e.setEmail(email);
        e.setDepartment(department);
        e.setPasswordHash(passwordEncoder.encode(DEFAULT_PASSWORD));
        e.setRole(role);
        return employeeRepository.save(e);
    }

    private Course course(String code, String title, boolean mandatory, int passingScore, int validityMonths) {
        Course c = new Course();
        c.setCode(code);
        c.setTitle(title);
        c.setMandatory(mandatory);
        c.setPassingScore(passingScore);
        c.setValidityMonths(validityMonths);
        return courseRepository.save(c);
    }
}