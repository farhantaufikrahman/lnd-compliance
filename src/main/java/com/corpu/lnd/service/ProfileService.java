package com.corpu.lnd.service;

import com.corpu.lnd.dto.ProfileResponse;
import com.corpu.lnd.entity.Employee;
import com.corpu.lnd.exception.ApiException;
import com.corpu.lnd.repository.EmployeeRepository;
import com.corpu.lnd.security.SessionService;
import com.corpu.lnd.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final EmployeeRepository employeeRepository;
    private final SessionService sessionService;

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(SessionUser user) {
        Employee employee = findCurrentEmployee(user);
        long ttl = sessionService.remainingTtlSeconds(user.nip());
        return new ProfileResponse(employee.getNip(), employee.getName(), employee.getEmail(),
                employee.getDepartment(), employee.getRole(),
                new ProfileResponse.SessionInfo(ttl > 0, Math.max(ttl, 0)));
    }

    @Transactional(readOnly = true)
    public Employee findCurrentEmployee(SessionUser user) {
        return employeeRepository.findByNip(user.nip())
                .orElseThrow(() -> ApiException.unauthorized("Session user no longer exists"));
    }
}