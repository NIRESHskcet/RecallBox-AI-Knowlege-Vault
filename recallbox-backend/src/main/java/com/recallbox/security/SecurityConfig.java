package com.recallbox.security;

import com.recallbox.config.AppProperties;
import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Two authentication mechanisms share one chain:
     *  - Google OAuth2 login (browser redirect flow, needs a short-lived HTTP session for the state/nonce; with several
     *    instances use sticky sessions during the login redirect only);
     *  - stateless JWT bearer tokens for every API call.
     * CSRF protection is disabled because API calls carry a bearer token (not a cookie); the two cookie-authenticated endpoints
     * are protected by SameSite + OriginGuard.
     */
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http,
                                    OAuth2LoginSuccessHandler successHandler,
                                    OAuth2LoginFailureHandler failureHandler,
                                    JsonSecurityHandlers jsonHandlers,
                                    @Qualifier("corsConfigurationSource") 
                                    CorsConfigurationSource corsSource,
                                    AppProperties props,
                                    SlidingWindowRateLimiter limiter,
                                    ApiErrorWriter writer) throws Exception {
        http
                .cors(c -> c.configurationSource(corsSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/**", "/oauth2/**", "/login/oauth2/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(jsonHandlers).accessDeniedHandler(jsonHandlers))
                .oauth2Login(o -> o
                        .loginPage("/api/v1/auth/google")   // suppresses Spring's generated /login page
                        .redirectionEndpoint(r -> r.baseUri("/api/v1/auth/google/callback"))
                        .successHandler(successHandler)
                        .failureHandler(failureHandler))
                .oauth2ResourceServer(r -> r
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(jsonHandlers)
                        .accessDeniedHandler(jsonHandlers))
                .addFilterAfter(new RateLimitFilter(props.getRateLimit(), limiter, writer), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.getCors().getAllowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Request-Id"));
        cfg.setExposedHeaders(List.of("Retry-After", "X-Request-Id"));
        cfg.setAllowCredentials(true);   // required for the refresh cookie; therefore origins are an explicit allow-list, never "*"
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }
}
