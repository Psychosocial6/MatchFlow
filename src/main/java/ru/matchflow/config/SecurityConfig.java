package ru.matchflow.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.matchflow.entities.UserRole;
import ru.matchflow.security.BrowserSession;
import ru.matchflow.services.JwtService;

import java.io.IOException;

@Configuration
@EnableConfigurationProperties({JwtProperties.class, EmailVerificationProperties.class, VkAuthProperties.class})
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtService jwtService;

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                                    FilterChain chain) throws ServletException, IOException {
                        if (BrowserSession.rejectsWrite(request)) {
                            response.sendError(HttpServletResponse.SC_FORBIDDEN);
                            return;
                        }
                        chain.doFilter(request, response);
                    }
                }, AuthorizationFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register",
                                "/api/auth/resend-verification", "/api/auth/vk/attempts",
                                "/api/auth/vk/login", "/api/auth/vk/register",
                                "/api/auth/password-reset/request", "/api/auth/password-reset/confirm").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/auth-lab/**", "/logo.png",
                                "/api/auth/verify-email", "/api/auth/vk/config", "/api/sports",
                                "/api/tournaments", "/api/tournaments/*", "/api/tournaments/*/participants",
                                "/match-updates", "/api/tournaments/*/matches",
                                "/api/tournaments/*/results").permitAll()
                        .anyRequest().hasAnyRole(UserRole.ADMIN.name(), UserRole.USER.name()))
                .oauth2ResourceServer(server -> server.bearerTokenResolver(BrowserSession::resolve).jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtService.authenticationConverter())));

        return http.build();
    }

    @Bean
    AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
