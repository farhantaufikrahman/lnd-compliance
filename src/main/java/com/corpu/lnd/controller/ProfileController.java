package com.corpu.lnd.controller;

import com.corpu.lnd.dto.ProfileResponse;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.service.ProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping("/api/profile")
    public ProfileResponse getProfile(@AuthenticationPrincipal SessionUser user) {
        return profileService.getProfile(user);
    }
}