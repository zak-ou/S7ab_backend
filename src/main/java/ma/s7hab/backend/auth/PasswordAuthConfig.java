package ma.s7hab.backend.auth;

import ma.s7hab.backend.user.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
class PasswordAuthConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    AuthenticationManager authenticationManager(UserRepository users, PasswordEncoder passwordEncoder) {
        var provider = new DaoAuthenticationProvider(email -> users.findByEmail(email)
                .map(user -> User.withUsername(user.getEmail()).password(user.getPasswordHash())
                        .authorities(new String[0]).build())
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials.")));
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
