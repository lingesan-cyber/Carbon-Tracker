package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.RecommendationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RecommendationHistoryRepository extends JpaRepository<RecommendationHistory, Long> {

    List<RecommendationHistory> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<RecommendationHistory> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<RecommendationHistory> findFirstByUserIdAndLanguageOrderByCreatedAtDesc(Long userId, String language);

    Optional<RecommendationHistory> findByIdAndUserId(Long id, Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM RecommendationHistory r WHERE r.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}
