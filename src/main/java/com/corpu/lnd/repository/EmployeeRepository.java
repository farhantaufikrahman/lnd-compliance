package com.corpu.lnd.repository;

import com.corpu.lnd.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    Optional<Employee> findByNip(String nip);

    boolean existsByNip(String nip);
}