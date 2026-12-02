package com.vecv.snop.api;

import com.vecv.snop.api.dto.AsmDtos.CycleResponse;
import com.vecv.snop.service.AsmCycleService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cycles")
public class AsmCycleController {

    private final AsmCycleService cycles;

    public AsmCycleController(AsmCycleService cycles) {
        this.cycles = cycles;
    }

    @GetMapping("/current")
    public CycleResponse current(@AuthenticationPrincipal Jwt jwt) {
        return cycles.current(jwt);
    }
}