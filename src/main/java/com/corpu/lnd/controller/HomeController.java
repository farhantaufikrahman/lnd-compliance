package com.corpu.lnd.controller;

import com.corpu.lnd.dto.HomeResponse;
import com.corpu.lnd.security.SessionUser;
import com.corpu.lnd.service.HomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HomeController {

    private final HomeService homeService;

    @GetMapping("/api/home")
    public HomeResponse getHome(@AuthenticationPrincipal SessionUser user) {
        return homeService.getHome(user);
    }
}