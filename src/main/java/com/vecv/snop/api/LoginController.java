package com.vecv.snop.api;

import com.vecv.snop.api.dto.LoginDtos.LoginRequest;
import com.vecv.snop.api.dto.LoginDtos.LoginResponse;
import com.vecv.snop.service.TokenService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LoginController {

    private final TokenService tokens;

    public LoginController(TokenService tokens) {
        this.tokens = tokens;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return tokens.login(request);
    }
}
