package com.corpu.lnd.service;

import com.corpu.lnd.dto.LoginRequest;
import com.corpu.lnd.dto.LoginResponse;
import com.corpu.lnd.entity.Employee;
import com.corpu.lnd.exception.ApiException;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.security.SessionService;
import com.corpu.lnd.security.SessionUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class AuthService {

    private static final String AUDIT_ENTITY = "Auth";

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final AuditService auditService;
    private final String dummyPasswordHash;

    public AuthService(EmployeeRepository employeeRepository, PasswordEncoder passwordEncoder,
                       SessionService sessionService, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.dummyPasswordHash = passwordEncoder.encode("timing-attack-mitigation");
    }
    // Sengaja tidak @Transactional: audit LOGIN_FAILED harus tetap tersimpan walau method melempar 401
    public LoginResponse login(LoginRequest request) {
        Optional<Employee> found = employeeRepository.findByNip(request.nip());
        String hashToCheck = found.map(Employee::getPasswordHash).orElse(dummyPasswordHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToCheck);

        if (found.isEmpty() || !passwordMatches) {
            auditService.record(AUDIT_ENTITY, request.nip(), "LOGIN_FAILED", request.nip(), null, null);
            throw ApiException.unauthorized("Invalid NIP or password");
        }

        Employee employee = found.get();
        String token = sessionService.create(employee.getNip(), employee.getRole());
        auditService.record(AUDIT_ENTITY, employee.getNip(), "LOGIN_SUCCESS", employee.getNip(),
                "session=none", "session=active");

        return new LoginResponse(token, "Bearer", sessionService.ttl().toSeconds(),
                employee.getNip(), employee.getName(), employee.getRole());
    }

    public void logout(SessionUser user, String token) {
        sessionService.invalidate(token, user.nip());
        auditService.record(AUDIT_ENTITY, user.nip(), "LOGOUT", user.nip(), "session=active", "session=revoked");
    }
}