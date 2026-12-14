package com.byteboxcodes.byteboxbackend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.byteboxcodes.byteboxbackend.entity.ShopRedemption;

public interface ShopRedemptionRepository extends JpaRepository<ShopRedemption, UUID> {

    List<ShopRedemption> findByUser_IdOrderByRedeemedAtDesc(UUID userId);

    boolean existsByUser_IdAndItemId(UUID userId, String itemId);
}
