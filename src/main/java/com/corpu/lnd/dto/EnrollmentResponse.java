package com.corpu.lnd.dto;

import com.corpu.lnd.entity.Enrollment;
import com.corpu.lnd.entity.EnrollmentStatus;

import java.time.LocalDateTime;

public record EnrollmentResponse(Long id, String employeeNip, String courseCode, String courseTitle,
                                 EnrollmentStatus status, Integer score, Integer passingScore,
                                 LocalDateTime completedAt, LocalDateTime expiredAt) {

    public static EnrollmentResponse from(Enrollment enrollment) {
        return new EnrollmentResponse(
                enrollment.getId(),
                enrollment.getEmployee().getNip(),
                enrollment.getCourse().getCode(),
                enrollment.getCourse().getTitle(),
                enrollment.getStatus(),
                enrollment.getScore(),
                enrollment.getCourse().getPassingScore(),
                enrollment.getCompletedAt(),
                enrollment.getExpiredAt());
    }
}