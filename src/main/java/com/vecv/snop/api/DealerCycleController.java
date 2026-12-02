package com.vecv.snop.api;

import com.vecv.snop.api.dto.CycleDtos.DealerCycleSummary;
import com.vecv.snop.service.IdentityService;
import com.vecv.snop.service.IndentReadService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dealers/{dealerId}/cycles/{cycleId}")
public class DealerCycleController {

    private final IdentityService identities;
    private final IndentReadService indentRead;

    public DealerCycleController(
            IdentityService identities,
            IndentReadService indentRead) {
        this.identities = identities;
        this.indentRead = indentRead;
    }

    @GetMapping("/summary")
    public DealerCycleSummary getDealerCycleSummary(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String dealerId,
            @PathVariable String cycleId) {
        identities.authorize(jwt, dealerId);
        return indentRead.summary(dealerId, cycleId);
    }
}
