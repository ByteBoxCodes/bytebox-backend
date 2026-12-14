package com.byteboxcodes.byteboxbackend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.byteboxcodes.byteboxbackend.entity.BytePassClaim;

public interface BytePassClaimRepository extends JpaRepository<BytePassClaim, UUID> {

    List<BytePassClaim> findByUser_Id(UUID userId);

    boolean existsByUser_IdAndLevelAndTrack(UUID userId, int level, String track);
}
