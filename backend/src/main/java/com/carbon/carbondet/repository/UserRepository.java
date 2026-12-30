package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    @Query("""
            SELECT u FROM User u
            WHERE (:search = '' OR LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:role IS NULL OR u.role = :role)
              AND (:active IS NULL OR u.active = :active)
            """)
    Page<User> searchAdminUsers(
            @Param("search") String search,
            @Param("role") com.carbon.carbondet.enums.Role role,
            @Param("active") Boolean active,
            Pageable pageable);

    long countByActiveTrue();

    long countByActiveFalse();

    long countByRole(com.carbon.carbondet.enums.Role role);

    java.util.List<User> findByRoleAndActiveTrue(com.carbon.carbondet.enums.Role role);

    long countByRoleAndActiveTrue(Role role);

    long countByRoleAndActiveFalse(Role role);

    long countByCreatedAtGreaterThanEqual(OffsetDateTime since);

    @Query("""
            SELECT COUNT(u) FROM User u
            WHERE u.role = com.carbon.carbondet.enums.Role.USER
              AND NOT EXISTS (
                  SELECT 1 FROM com.carbon.carbondet.entity.OrganizationEmployee oe
                  WHERE oe.user.id = u.id
              )
            """)
    long countStandaloneUsers();

    @Query("""
            SELECT COUNT(u) FROM User u
            WHERE u.role = com.carbon.carbondet.enums.Role.USER
              AND u.active = :active
              AND NOT EXISTS (
                  SELECT 1 FROM com.carbon.carbondet.entity.OrganizationEmployee oe
                  WHERE oe.user.id = u.id
              )
            """)
    long countStandaloneUsersByActive(@Param("active") boolean active);

    @Query("""
            SELECT COUNT(u) FROM User u
            WHERE u.role = com.carbon.carbondet.enums.Role.USER
              AND u.createdAt >= :since
              AND NOT EXISTS (
                  SELECT 1 FROM com.carbon.carbondet.entity.OrganizationEmployee oe
                  WHERE oe.user.id = u.id
              )
            """)
    long countStandaloneUsersCreatedSince(@Param("since") OffsetDateTime since);

    @Modifying
    @Query("""
            UPDATE User u
               SET u.welcomeEmailStatus = 'PENDING',
                   u.welcomeEmailEligible = false
             WHERE u.id = :userId
               AND u.welcomeEmailEligible = true
               AND u.welcomeEmailStatus = 'NONE'
               AND u.mustChangePassword = false
            """)
    int claimWelcomeEmailSend(@Param("userId") Long userId);

    @Modifying
    @Query("""
            UPDATE User u
               SET u.welcomeEmailStatus = :status,
                   u.welcomeEmailSentAt = :sentAt
             WHERE u.id = :userId
            """)
    void updateWelcomeEmailResult(
            @Param("userId") Long userId,
            @Param("status") String status,
            @Param("sentAt") OffsetDateTime sentAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM User u WHERE u.id IN :userIds")
    void deleteAllByIdIn(@Param("userIds") java.util.List<Long> userIds);
}