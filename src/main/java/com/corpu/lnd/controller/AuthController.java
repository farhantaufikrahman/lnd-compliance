package com.corpu.lnd.controller;

import com.corpu.lnd.dto.LoginRequest;
import com.corpu.lnd.dto.LoginResponse;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.security.TokenAuthFilter;
import com.corpu.lnd.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal SessionUser user,
                                       @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        authService.logout(user, TokenAuthFilter.extractToken(authorization));
        return ResponseEntity.noContent().build();
    }
}