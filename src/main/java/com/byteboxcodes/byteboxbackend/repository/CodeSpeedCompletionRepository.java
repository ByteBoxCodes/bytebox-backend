package com.byteboxcodes.byteboxbackend.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.byteboxcodes.byteboxbackend.entity.CodeSpeedLevelCompletion;
import com.byteboxcodes.byteboxbackend.entity.User;

public interface CodeSpeedCompletionRepository extends JpaRepository<CodeSpeedLevelCompletion, UUID> {

    List<CodeSpeedLevelCompletion> findByUserOrderByLevelNumberAsc(User user);

    Optional<CodeSpeedLevelCompletion> findByUserAndLevelNumber(User user, Integer levelNumber);
}
