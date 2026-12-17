package com.game.chess.Service;

import com.game.chess.DTO.TokenResponse;
import com.game.chess.Exception.RefreshTokenException;
import com.game.chess.Model.RefreshToken;
import com.game.chess.Model.User;
import com.game.chess.Repository.RefreshTokenRepository;
import com.game.chess.Security.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
public class RefreshTokenService {
    private static final long REFRESH_TOKEN_TTL_SECONDS = 7 * 24 * 60 * 60;
    private final RefreshTokenRepository repository;
    private final JwtService jwtService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, JwtService jwtService) {
        this.repository = repository;
        this.jwtService = jwtService;
    }

    @Transactional
    public String createRefreshToken(User user) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new RefreshToken(user, hash(raw), Instant.now().plusSeconds(REFRESH_TOKEN_TTL_SECONDS)));
        return raw;
    }

    @Transactional(noRollbackFor = RefreshTokenException.class)
    public RefreshToken verifyExpiration(RefreshToken token) {
        if (!token.getExpiryDate().isAfter(Instant.now())) {
            token.revoke();
            throw new RefreshTokenException("Refresh token has expired");
        }
        return token;
    }

    @Transactional(noRollbackFor = RefreshTokenException.class)
    public TokenResponse rotateRefreshToken(String rawToken) {
        RefreshToken token = repository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new RefreshTokenException("Invalid refresh token"));
        if (token.isRevoked()) {
            repository.revokeAllByUserId(token.getUser().getId());
            throw new RefreshTokenException("Refresh token reuse detected; all sessions were revoked");
        }
        verifyExpiration(token);
        token.revoke();
        User user = token.getUser();
        return new TokenResponse(jwtService.generateToken(user), createRefreshToken(user));
    }

    @Transactional
    public void revokeRefreshToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        repository.findByTokenHashForUpdate(hash(rawToken)).ifPresent(RefreshToken::revoke);
    }

    private String hash(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) throw new RefreshTokenException("Invalid refresh token");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
