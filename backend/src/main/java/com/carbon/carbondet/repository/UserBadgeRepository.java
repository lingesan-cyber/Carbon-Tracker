package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.UserBadge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserBadgeRepository extends JpaRepository<UserBadge, Long> {

    @Query("SELECT ub FROM UserBadge ub JOIN FETCH ub.badge WHERE ub.user.id = :userId ORDER BY ub.earnedAt DESC")
    List<UserBadge> findAllByUserIdOrderByEarnedAtDesc(@Param("userId") Long userId);

    Optional<UserBadge> findByUserIdAndBadgeId(Long userId, Long badgeId);

    boolean existsByUserIdAndBadgeId(Long userId, Long badgeId);

    @Query("SELECT CASE WHEN COUNT(ub) > 0 THEN true ELSE false END FROM UserBadge ub WHERE ub.user.id = :userId AND ub.badge.name = :badgeName")
    boolean existsByUserIdAndBadgeName(@Param("userId") Long userId, @Param("badgeName") String badgeName);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM UserBadge ub WHERE ub.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}
