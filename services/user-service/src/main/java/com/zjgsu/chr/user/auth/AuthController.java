package com.zjgsu.chr.user.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthAccountRepository accounts;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final byte[] secret;
    public AuthController(AuthAccountRepository accounts, @Value("${JWT_SECRET:}") String secret) {
        this.accounts = accounts;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length < 32) throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
    }
    @Bean
    ApplicationRunner seedAccounts(@Value("${DEMO_ADMIN_PASSWORD:}") String adminPassword,
                                   @Value("${DEMO_USER_PASSWORD:}") String userPassword) {
        return args -> {
            seed("admin", adminPassword, "ADMIN");
            seed("student", userPassword, "USER");
        };
    }
    private void seed(String username, String password, String role) {
        if (!accounts.existsById(username) && !password.isBlank())
            accounts.save(new AuthAccount(username, encoder.encode(password), role));
    }
    record LoginRequest(String username, String password) {}
    @GetMapping("/me")
    public Map<String, String> me(@RequestHeader("X-User-Name") String username,
                                  @RequestHeader("X-User-Role") String role) {
        return Map.of("username", username, "role", role);
    }
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody LoginRequest request) throws Exception {
        AuthAccount account = request.username() == null ? null : accounts.findById(request.username()).orElse(null);
        if (account == null || request.password() == null || !encoder.matches(request.password(), account.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        Instant now = Instant.now();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
            .issuer("petcare-user-service").subject(account.getUsername()).claim("role", account.getRole())
            .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(3600))).build());
        token.sign(new MACSigner(secret));
        return Map.of("access_token", token.serialize(), "token_type", "Bearer", "expires_in", 3600, "role", account.getRole());
    }
}
