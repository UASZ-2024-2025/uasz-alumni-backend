package com.uasz.alumni.alumnistudentcompany.config;

import com.uasz.alumni.alumnistudentcompany.jwt.JwtAuthenticationFilter;
import com.uasz.alumni.alumnistudentcompany.jwt.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Configuration de sécurité de base : API stateless, sondes de santé publiques.
 * <ul>
 *   <li>{@code /internal/**} : réservé aux autres microservices (jeton de service, rôle SERVICE, ADR-0010) ;
 *       un jeton utilisateur y reçoit 403.</li>
 *   <li>Le reste : réservé aux utilisateurs (un jeton de service y reçoit 403). Les règles par endpoint
 *       (selon les contrats) sont portées par @PreAuthorize sur les contrôleurs.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(proxyTargetClass = true) // proxy CGLIB : le contrôleur reste détecté par Spring MVC
public class SecurityConfig {

    private static final String[] USER_ROLES = {"ETUDIANT", "ALUMNI", "ENSEIGNANT", "ENTREPRISE", "ADMINISTRATEUR"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
                                            @Value("${security.api.prefix}") String p) throws Exception {
        http
            // API sans état : jeton JWT dans l'en-tête Authorization, aucun cookie de session, donc pas de CSRF possible.
            .csrf(AbstractHttpConfigurer::disable) // NOSONAR java:S4502
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers(p + "/internal/**").hasRole(JwtService.SERVICE_ROLE)
                .anyRequest().hasAnyRole(USER_ROLES))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"code\":\"UNAUTHORIZED\",\"message\":\"Authentification requise ou invalide.\"}");
                })
                // Réponse écrite directement : le gestionnaire par défaut passe par sendError(403), donc par /error,
                // où le filtre JWT ne s'exécute pas ; la requête y devenait anonyme et repartait en 401.
                .accessDeniedHandler((req, res, ex) -> {
                    res.setStatus(403);
                    res.setContentType("application/json");
                    res.setCharacterEncoding("UTF-8");
                    res.getWriter().write("{\"code\":\"FORBIDDEN\",\"message\":\"Accès refusé.\"}");
                }))
            .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
