package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    @Query("SELECT t FROM PasswordResetToken t WHERE t.user.id = :userId AND t.isUsed = false ORDER BY t.createdAt DESC")
    List<PasswordResetToken> findActiveTokensByUserId(@Param("userId") Long userId);

    @Query("SELECT t FROM PasswordResetToken t WHERE LOWER(t.user.email) = LOWER(:email) AND t.isUsed = false ORDER BY t.createdAt DESC")
    List<PasswordResetToken> findActiveTokensByEmail(@Param("email") String email);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PasswordResetToken t WHERE t.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}
