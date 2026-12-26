package com.harugom.backend.auth;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class SocialTokenVerifier {
    private final Map<String, Provider> providers;
    private final Clock clock;

    SocialTokenVerifier(
        @Value("${app.auth.google.client-id}") String googleClientId,
        @Value("${app.auth.kakao.client-id}") String kakaoClientId,
        Clock clock
    ) {
        this.clock = clock;
        this.providers = Map.of(
            "google", new Provider(
                googleClientId,
                Set.of("https://accounts.google.com", "accounts.google.com"),
                decoder("https://www.googleapis.com/oauth2/v3/certs")
            ),
            "kakao", new Provider(
                kakaoClientId,
                Set.of("https://kauth.kakao.com"),
                decoder("https://kauth.kakao.com/.well-known/jwks.json")
            )
        );
    }

    Optional<SocialAccountEntity.Key> verify(String provider, String credential) {
        Provider config = provider == null ? null : providers.get(provider);

        if (config == null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "지원하지 않는 로그인 방식입니다."
            );
        }

        if (config.clientId().isBlank()) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "소셜 로그인 설정이 필요합니다."
            );
        }

        if (credential == null || credential.isBlank()) {
            return Optional.empty();
        }

        try {
            Jwt jwt = config.decoder().decode(credential);
            String issuer = jwt.getClaimAsString("iss");
            String subject = jwt.getSubject();

            if (issuer == null || !config.issuers().contains(issuer)
                || !List.of(config.clientId()).equals(jwt.getAudience())
                || jwt.getExpiresAt() == null
                || !jwt.getExpiresAt().isAfter(clock.instant())
                || subject == null || subject.isBlank()) {
                return Optional.empty();
            }

            return Optional.of(
                new SocialAccountEntity.Key(provider, AuthTokens.hash(subject))
            );
        } catch (BadJwtException exception) {
            return Optional.empty();
        } catch (JwtException exception) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "소셜 인증 서버에 연결할 수 없습니다."
            );
        }
    }

    private static JwtDecoder decoder(String uri) {
        return NimbusJwtDecoder.withJwkSetUri(uri)
            .jwsAlgorithm(SignatureAlgorithm.RS256)
            .build();
    }

    private record Provider(String clientId, Set<String> issuers, JwtDecoder decoder) {
    }
}
