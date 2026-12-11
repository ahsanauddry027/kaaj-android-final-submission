package app.kaaj.identity.internal;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Session-based security for the single-page app (context file §17 "Security setup in words", decision 10):
 * an HttpOnly session cookie, CSRF protection with the token in the {@code XSRF-TOKEN} cookie and the
 * {@code X-XSRF-TOKEN} header, and role rules by path. Ownership checks ("this job is yours") are in the
 * services. Configured Google sign-in uses this same session and role checks.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contextRepository,
                                            GoogleLoginSuccessHandler googleSuccess, ObjectProvider<ClientRegistrationRepository> registrations,
                                            AppUserRepository users,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver problems) throws Exception {
        http
                .csrf(csrf -> csrf.spa())
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/notifications", "/api/v1/notifications/**").hasAnyRole("SEEKER", "EMPLOYER")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/employer/**").hasRole("EMPLOYER")
                        .requestMatchers("/api/v1/me", "/api/v1/files/**").authenticated()
                        // The job seeker's own pages: profile, saved jobs, applications.
                        .requestMatchers("/api/v1/me/**").hasRole("SEEKER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/jobs/*/applications").hasRole("SEEKER")
                        .requestMatchers("/api/v1/auth/**", "/api/v1/taxonomy/**", "/api/v1/jobs/**").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) ->
                                problems.resolveException(request, response, null, ex))
                        .accessDeniedHandler((request, response, ex) ->
                                problems.resolveException(request, response, null, ex)))
                .logout(logout -> logout
                        .logoutUrl("/api/v1/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // The admin page shows uploaded PDFs in a frame from the same site.
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                // An API answers 401 instead of remembering the page for a redirect after sign-in.
                .requestCache(cache -> cache.disable())
                .addFilterAfter(new SuspendedUserFilter(users, problems), SecurityContextHolderFilter.class)
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable());
        if (registrations.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth.loginPage("/login").failureUrl("/login?error=auth.google.invalid").successHandler(googleSuccess));
        }
        return http.build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authenticationManager(KaajUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
