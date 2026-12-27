package live.krikbuzz;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {
    record User(String email, String name, String role) {}
    record Session(String token, User user) {}

    private final Accounts accounts;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;

    Session signup(String email, String password, String name) {
        email = normalize(email);
        validatePassword(password);
        if (accounts.existsById(email)) throw duplicate();
        try {
            // Persist, never merge, so concurrent signup cannot overwrite an account.
            return session(registration.create(email, name.strip(), passwords.encode(password), "fan"));
        } catch (DataIntegrityViolationException e) {
            throw duplicate();
        }
    }

    private final Registration registration;
    AuthService(Accounts accounts, PasswordEncoder passwords, JwtEncoder tokens, Registration registration) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.tokens = tokens;
        this.registration = registration;
    }

    Session login(String email, String password) {
        validatePassword(password);
        Account account = accounts.findById(normalize(email)).orElse(null);
        if (account == null || !passwords.matches(password, account.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        return session(account);
    }

    @Bean
    SmartInitializingSingleton seedAdmin(@Value("${app.admin-email}") String email,
                                         @Value("${app.admin-password}") String password) {
        return () -> {
            if (email.isBlank() && password.isBlank()) return;
            if (email.isBlank() || password.length() < 12) {
                throw new IllegalArgumentException("Set an admin email and a password of at least 12 characters");
            }
            validatePassword(password);
            var existing = accounts.findById(normalize(email));
            if (existing.isPresent()) {
                if (!existing.get().role.equals("admin")) {
                    throw new IllegalStateException("Admin email is already registered as a fan");
                }
                return;
            }
            try {
                registration.create(normalize(email), "Match admin", passwords.encode(password), "admin");
            } catch (DataIntegrityViolationException e) {
                if (accounts.findById(normalize(email)).filter(a -> a.role.equals("admin")).isEmpty()) throw e;
            }
        };
    }

    private Session session(Account account) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("krikbuzz-live").subject(account.email)
            .issuedAt(now).expiresAt(now.plusSeconds(8 * 3600)).claim("role", account.role).build();
        String token = tokens.encode(JwtEncoderParameters.from(
            JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Session(token, new User(account.email, account.name, account.role));
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void validatePassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 UTF-8 bytes");
        }
    }

    private static ResponseStatusException duplicate() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
    }
}
