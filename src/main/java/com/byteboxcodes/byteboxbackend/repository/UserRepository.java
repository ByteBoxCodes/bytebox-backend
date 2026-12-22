package com.byteboxcodes.byteboxbackend.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.byteboxcodes.byteboxbackend.dto.LeaderboardResponse;
import com.byteboxcodes.byteboxbackend.entity.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    @Query(value = """
                SELECT new com.byteboxcodes.byteboxbackend.dto.LeaderboardResponse(
                    u.username, u.name, u.avatarUrl, COALESCE(u.points, 0), u.level, u.levelXp,
                    COALESCE((SELECT COUNT(DISTINCT s.problem.id) FROM com.byteboxcodes.byteboxbackend.entity.Submission s WHERE s.user.id = u.id AND s.status = 'ACCEPTED'), 0L),
                    u.isPremium,
                    u.activeTitle, u.activeAvatar, u.activeCard
                )
                FROM User u
                WHERE (:search IS NULL OR LOWER(u.name) LIKE :search OR LOWER(u.username) LIKE :search)
                ORDER BY COALESCE(u.points, 0) DESC, u.username ASC
            """,
            countQuery = """
                SELECT COUNT(u)
                FROM User u
                WHERE (:search IS NULL OR LOWER(u.name) LIKE :search OR LOWER(u.username) LIKE :search)
            """)
    Page<LeaderboardResponse> getLeaderboardByPoints(@Param("search") String search, Pageable pageable);

    @Query(value = """
                SELECT new com.byteboxcodes.byteboxbackend.dto.LeaderboardResponse(
                    u.username, u.name, u.avatarUrl, COALESCE(u.points, 0), u.level, u.levelXp,
                    (SELECT COUNT(DISTINCT s.problem.id) FROM com.byteboxcodes.byteboxbackend.entity.Submission s WHERE s.user.id = u.id AND s.status = 'ACCEPTED'),
                    u.isPremium,
                    u.activeTitle, u.activeAvatar, u.activeCard
                )
                FROM User u
                WHERE (:search IS NULL OR LOWER(u.name) LIKE :search OR LOWER(u.username) LIKE :search)
                ORDER BY (SELECT COUNT(DISTINCT s.problem.id) FROM com.byteboxcodes.byteboxbackend.entity.Submission s WHERE s.user.id = u.id AND s.status = 'ACCEPTED') DESC, COALESCE(u.points, 0) DESC, u.username ASC
            """,
            countQuery = """
                SELECT COUNT(u)
                FROM User u
                WHERE (:search IS NULL OR LOWER(u.name) LIKE :search OR LOWER(u.username) LIKE :search)
            """)
    Page<LeaderboardResponse> getLeaderboardBySolved(@Param("search") String search, Pageable pageable);
}
