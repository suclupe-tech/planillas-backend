package com.planillapro.backend.auth;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planillapro.backend.auth.dto.LoginRequestDTO;
import com.planillapro.backend.auth.dto.LoginResponseDTO;

import com.planillapro.backend.security.limite.IpCliente;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public LoginResponseDTO login(@Valid @RequestBody LoginRequestDTO request, HttpServletRequest http) {
        return authService.login(request, IpCliente.de(http));
    }
}