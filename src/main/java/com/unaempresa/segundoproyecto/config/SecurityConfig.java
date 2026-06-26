package com.unaempresa.segundoproyecto.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.unaempresa.segundoproyecto.security.JwtAuthenticationFilter;
import com.unaempresa.segundoproyecto.security.JwtService;
import com.unaempresa.segundoproyecto.service.UsuarioDetailsService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity  // habilita @PreAuthorize en los controladores (Módulo 6)
public class SecurityConfig {

    private final JwtService jwtService;
    private final UsuarioDetailsService usuarioDetailsService;

    public SecurityConfig(JwtService jwtService,
            UsuarioDetailsService usuarioDetailsService) {
        this.jwtService = jwtService;
        this.usuarioDetailsService = usuarioDetailsService;
    }

    // Bean del filtro — sin @Component para evitar el doble registro como filtro de servlet.
    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(jwtService, usuarioDetailsService);
    }

    // SecurityFilterChain para la API REST (/api/**).
    // @Order(1): tiene prioridad sobre el filtro web.
    // securityMatcher: solo aplica a rutas que empiecen por /api/.
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/**")

            // Sin CSRF: la API es stateless; no hay cookies de sesión que proteger.
            .csrf(csrf -> csrf.disable())

            // Sin sesión: cada petición es independiente y lleva su propio JWT.
            .sessionManagement(sm ->
                sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> auth
                // El endpoint de login es público — aquí se obtiene el token.
                .requestMatchers("/api/auth/**").permitAll()
                // Las lecturas las puede hacer cualquier usuario autenticado.
                .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("USER", "ADMIN")
                // Las escrituras solo el administrador.
                .requestMatchers("/api/**").hasRole("ADMIN")
            )

            // Filtro JWT: extrae y valida el token Bearer antes del filtro de credenciales.
            .addFilterBefore(jwtAuthenticationFilter(),
                UsernamePasswordAuthenticationFilter.class)

            // Respuestas 401/403 en JSON (no redirección al formulario de login).
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> {
                    res.setStatus(401);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(
                        "{\"status\":401,\"error\":\"Unauthorized\"," +
                        "\"mensaje\":\"Autenticación requerida.\"}");
                })
                .accessDeniedHandler((req, res, e) -> {
                    res.setStatus(403);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(
                        "{\"status\":403,\"error\":\"Forbidden\"," +
                        "\"mensaje\":\"No tienes permisos para esta operación.\"}");
                })
            );

        return http.build();
    }

    // SecurityFilterChain para la web MVC (todo lo que no sea /api/**).
    // @Order(2): se evalúa después del filtro de la API.
    @Bean
    @Order(2)
    public SecurityFilterChain webSecurityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                // Recursos públicos: login, recursos estáticos, consola H2.
                .requestMatchers("/login", "/css/**", "/js/**", "/images/**").permitAll()
                .requestMatchers("/h2-console/**").permitAll()

                // Operaciones de escritura → solo ADMIN.
                .requestMatchers("/clientes/nuevo", "/clientes/guardar",
                                 "/clientes/editar/**", "/clientes/borrar/**").hasRole("ADMIN")
                .requestMatchers("/productos/nuevo", "/productos/guardar",
                                 "/productos/borrar/**").hasRole("ADMIN")
                .requestMatchers("/pedidos/nuevo", "/pedidos/guardar",
                                 "/pedidos/borrar/**").hasRole("ADMIN")

                // Todo lo demás requiere haber iniciado sesión.
                .anyRequest().authenticated()
            )

            // Formulario de login personalizado.
            // loginPage("/login"): nuestra vista Thymeleaf (GET /login).
            // Spring Security procesa el POST /login automáticamente.
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/clientes/lista", true)
                .failureUrl("/login?error=true")
                .permitAll()
            )

            // POST /logout — Spring Security exige POST para evitar CSRF via GET.
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout=true")
                .permitAll()
            )

            // Página de acceso denegado para usuarios autenticados sin el rol.
            .exceptionHandling(ex -> ex
                .accessDeniedPage("/error/403")
            )

            // Deshabilita CSRF para la consola H2 (sus formularios no incluyen el token).
            // Solo para desarrollo; en producción la consola H2 no debe estar expuesta.
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/h2-console/**")
            )

            // Permite iframes de H2 Console (mismo origen).
            // Solo para desarrollo; en producción mantener el bloqueo por defecto.
            .headers(headers ->
                headers.frameOptions(fo -> fo.sameOrigin())
            );

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
