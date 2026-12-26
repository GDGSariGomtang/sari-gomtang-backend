package com.harugom.backend.auth;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SocialAccountRepository
    extends JpaRepository<SocialAccountEntity, SocialAccountEntity.Key> {

    boolean existsByUserIdAndIdProvider(UUID userId, String provider);

    @Query("""
        SELECT a.id.provider
        FROM SocialAccountEntity a
        WHERE a.userId = :userId
        ORDER BY a.id.provider
        """)
    List<String> findProvidersByUserId(@Param("userId") UUID userId);

    void deleteAllByUserId(UUID userId);
}
