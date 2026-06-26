package com.unaempresa.segundoproyecto.controller.api;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.unaempresa.segundoproyecto.dto.LoginRequestDto;
import com.unaempresa.segundoproyecto.dto.LoginResponseDto;
import com.unaempresa.segundoproyecto.security.JwtService;
import com.unaempresa.segundoproyecto.service.UsuarioDetailsService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthRestController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UsuarioDetailsService usuarioDetailsService;

    public AuthRestController(AuthenticationManager authenticationManager,
            JwtService jwtService,
            UsuarioDetailsService usuarioDetailsService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.usuarioDetailsService = usuarioDetailsService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(
            @Valid @RequestBody LoginRequestDto request) {

        // authenticate() delega en UsuarioDetailsService + BCryptPasswordEncoder.
        // Si las credenciales son inválidas lanza BadCredentialsException → 401.
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(
                request.getUsername(), request.getPassword()));

        UserDetails userDetails =
            usuarioDetailsService.loadUserByUsername(request.getUsername());

        List<String> roles = userDetails.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .collect(Collectors.toList());

        String token = jwtService.generateToken(request.getUsername(), roles);

        return ResponseEntity.ok(LoginResponseDto.builder()
            .token(token)
            .username(request.getUsername())
            .roles(roles)
            .expiresIn(86400000L)
            .build());
    }
}

