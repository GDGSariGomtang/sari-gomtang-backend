package com.harugom.backend.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {
    private final CurrentUser currentUser;
    private final PasswordAccountService accounts;
    private final AppSessions sessions;

    AuthController(CurrentUser currentUser, PasswordAccountService accounts, AppSessions sessions) {
        this.currentUser = currentUser;
        this.accounts = accounts;
        this.sessions = sessions;
    }

    @PostMapping("/signup")
    public ResponseEntity<PasswordAccountService.Profile> signup(@Valid @RequestBody Credentials credentials) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(accounts.register(credentials.email(), credentials.password(), null));
    }

    @PostMapping("/credentials")
    public ResponseEntity<PasswordAccountService.Profile> registerExisting(@Valid @RequestBody Credentials credentials) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(accounts.register(credentials.email(), credentials.password(), currentUser.id()));
    }

    @PostMapping("/login")
    public ResponseEntity<AppSessions.Tokens> login(@Valid @RequestBody Credentials credentials) {
        return tokenResponse(accounts.login(credentials.email(), credentials.password()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AppSessions.Tokens> refresh(@Valid @RequestBody RefreshRequest request) {
        return tokenResponse(sessions.refresh(request.refreshToken()));
    }

    private static ResponseEntity<AppSessions.Tokens> tokenResponse(AppSessions.Tokens tokens) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .header(HttpHeaders.PRAGMA, "no-cache")
            .body(tokens);
    }

    @GetMapping("/me")
    public PasswordAccountService.Profile me() {
        return accounts.profile(currentUser.id());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        sessions.revoke(currentUser.principal());
        return ResponseEntity.noContent().build();
    }

    public record Credentials(
        @NotBlank @Email @Size(max = 254) @Pattern(regexp = "[!-~]+@[a-z0-9.-]+[.][a-z0-9-]+") String email,
        @NotBlank @Size(max = 256) String password
    ) {
        public Credentials {
            if (email != null) {
                email = email.strip().toLowerCase(Locale.ROOT);
            }
            if (password != null) {
                password = Normalizer.normalize(password, Normalizer.Form.NFC);
            }
        }

        @Override
        public String toString() {
            return "Credentials[redacted]";
        }
    }

    public record RefreshRequest(@NotNull @Pattern(regexp = AuthTokens.TOKEN_PATTERN) String refreshToken) {
    }

}
