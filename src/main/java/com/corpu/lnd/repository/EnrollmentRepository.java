package com.corpu.lnd.repository;

import com.corpu.lnd.entity.Enrollment;
import com.corpu.lnd.entity.EnrollmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    @Query("""
           SELECT COUNT(e) FROM Enrollment e
           WHERE e.employee.id = :employeeId
             AND e.course.id = :courseId
             AND ( e.status IN :pendingStatuses
                   OR (e.status = :completed AND e.expiredAt > :now) )
           """)
    long countActive(@Param("employeeId") Long employeeId,
                     @Param("courseId") Long courseId,
                     @Param("pendingStatuses") Collection<EnrollmentStatus> pendingStatuses,
                     @Param("completed") EnrollmentStatus completed,
                     @Param("now") LocalDateTime now);

    default boolean existsActive(Long employeeId, Long courseId, LocalDateTime now) {
        return countActive(employeeId, courseId,
                List.of(EnrollmentStatus.ASSIGNED, EnrollmentStatus.IN_PROGRESS),
                EnrollmentStatus.COMPLETED, now) > 0;
    }

    @Query("SELECT e FROM Enrollment e JOIN FETCH e.course WHERE e.employee.nip = :nip")
    List<Enrollment> findAllByEmployeeNipWithCourse(@Param("nip") String nip);

    @EntityGraph(attributePaths = {"employee", "course"})
    Optional<Enrollment> findWithEmployeeAndCourseById(Long id);
}