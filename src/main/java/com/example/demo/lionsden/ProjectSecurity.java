package com.example.demo.lionsden;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import java.util.Locale;

@Configuration
public class ProjectSecurity {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService userDetailsService(ProjectStore store) {
        return input -> {
            String username = input.trim().toLowerCase(Locale.ROOT);
            if (!username.matches("[a-z0-9_]{3,32}")) throw new UsernameNotFoundException("Invalid credentials");
            var account = store.account(username);
            if (account == null) throw new UsernameNotFoundException("Invalid credentials");
            return User.withUsername(username).password(account.getString("passwordHash")).roles("USER").build();
        };
    }
    @Bean SecurityFilterChain projectFilter(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login.html", "/register.html", "/project.css", "/project.js", "/project/csrf", "/project/register", "/error", "/favicon.ico").permitAll()
                .requestMatchers("/ai/user", "/ai/users", "/user.html").denyAll()
                .anyRequest().authenticated())
            .formLogin(login -> login.loginPage("/login.html").loginProcessingUrl("/login")
                .defaultSuccessUrl("/gameday.html", true).failureUrl("/login.html?error").permitAll())
            .logout(logout -> logout.logoutUrl("/logout").logoutSuccessUrl("/login.html?logout").permitAll());
        // CSRF protection stays enabled, including for the original travel planner.
        return http.build();
    }
}
