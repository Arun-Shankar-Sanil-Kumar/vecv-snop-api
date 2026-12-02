package com.vecv.snop.api;

import com.vecv.snop.api.dto.IdentityDtos.CurrentUser;
import com.vecv.snop.service.IdentityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
public class IdentityController {

    private final IdentityService identities;

    public IdentityController(IdentityService identities) {
        this.identities = identities;
    }

    @GetMapping("/me")
    public CurrentUser getCurrentUser(
            @AuthenticationPrincipal Jwt jwt) {
        return identities.currentUser(jwt);
    }
}
