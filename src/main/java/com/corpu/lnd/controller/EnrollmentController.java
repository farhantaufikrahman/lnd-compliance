package com.corpu.lnd.controller;

import com.corpu.lnd.dto.EnrollRequest;
import com.corpu.lnd.dto.EnrollmentResponse;
import com.corpu.lnd.dto.SubmitScoreRequest;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.service.EnrollmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PreAuthorize("hasRole('LEARNING_ADMIN')")
    @PostMapping
    public ResponseEntity<EnrollmentResponse> enroll(@Valid @RequestBody EnrollRequest request,
                                                     @AuthenticationPrincipal SessionUser user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.enroll(request, user));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    @PostMapping("/{id}/submit-score")
    public EnrollmentResponse submitScore(@PathVariable Long id,
                                          @Valid @RequestBody SubmitScoreRequest request,
                                          @AuthenticationPrincipal SessionUser user) {
        return enrollmentService.submitScore(id, request, user);
    }
}