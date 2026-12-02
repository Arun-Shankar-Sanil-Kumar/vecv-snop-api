package com.vecv.snop.api;

import com.vecv.snop.api.dto.AsmDtos.AsmProfile;
import com.vecv.snop.service.AsmProfileService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
public class AsmProfileController {

    private final AsmProfileService profiles;

    public AsmProfileController(AsmProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public AsmProfile currentProfile(@AuthenticationPrincipal Jwt jwt) {
        return profiles.currentProfile(jwt);
    }
}