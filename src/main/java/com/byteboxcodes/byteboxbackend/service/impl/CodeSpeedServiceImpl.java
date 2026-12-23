package com.byteboxcodes.byteboxbackend.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteRequest;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedCompleteResponse;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedLevelDto;
import com.byteboxcodes.byteboxbackend.dto.CodeSpeedStateResponse;
import com.byteboxcodes.byteboxbackend.entity.CodeSpeedLevelCompletion;
import com.byteboxcodes.byteboxbackend.entity.User;
import com.byteboxcodes.byteboxbackend.repository.CodeSpeedCompletionRepository;
import com.byteboxcodes.byteboxbackend.repository.UserRepository;
import com.byteboxcodes.byteboxbackend.service.CodeSpeedService;
import com.byteboxcodes.byteboxbackend.service.impl.CodeSpeedCatalog.LevelDefinition;
import com.byteboxcodes.byteboxbackend.util.LevelSyncUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CodeSpeedServiceImpl implements CodeSpeedService {

    private final CodeSpeedCompletionRepository completionRepository;
    private final UserRepository userRepository;

    private User getOptionalAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        String email = authentication.getName();
        return userRepository.findByEmail(email).orElse(null);
    }

    private User getRequiredAuthenticatedUser() {
        User user = getOptionalAuthenticatedUser();
        if (user == null) {
            throw new RuntimeException("Please login to save Code Speed progress");
        }
        return user;
    }

    @Override
    public CodeSpeedStateResponse getState() {
        User user = getOptionalAuthenticatedUser();
        Map<Integer, CodeSpeedLevelCompletion> completionMap = user == null
                ? Map.of()
                : completionRepository.findByUserOrderByLevelNumberAsc(user).stream()
                        .collect(Collectors.toMap(
                                CodeSpeedLevelCompletion::getLevelNumber,
                                Function.identity()));

        int highestUnlocked = 1;
        for (LevelDefinition def : CodeSpeedCatalog.LEVELS) {
            if (completionMap.containsKey(def.levelNumber())) {
                highestUnlocked = Math.min(
                        CodeSpeedCatalog.LEVELS.size(),
                        Math.max(highestUnlocked, def.levelNumber() + 1));
            }
        }

        final int maxUnlocked = highestUnlocked;
        List<CodeSpeedLevelDto> levelDtos = CodeSpeedCatalog.LEVELS.stream()
                .map(def -> {
                    CodeSpeedLevelCompletion completion = completionMap.get(def.levelNumber());
                    boolean unlocked = def.levelNumber() == 1 || def.levelNumber() <= maxUnlocked;
                    return CodeSpeedLevelDto.builder()
                            .levelNumber(def.levelNumber())
                            .title(def.title())
                            .difficulty(def.difficulty())
                            .language(def.language())
                            .timeLimitSeconds(def.timeLimitSeconds())
                            .xpReward(def.xpReward())
                            .snippet(def.snippet())
                            .unlocked(unlocked)
                            .completed(completion != null)
                            .bestWpm(completion != null ? completion.getBestWpm() : null)
                            .bestAccuracy(completion != null ? completion.getBestAccuracy() : null)
                            .bestTimeLeftSeconds(completion != null ? completion.getBestTimeLeftSeconds() : null)
                            .build();
                })
                .toList();

        int totalXpEarned = completionMap.values().stream()
                .mapToInt(c -> c.getXpAwarded() == null ? 0 : c.getXpAwarded())
                .sum();

        int userPoints = user != null && user.getPoints() != null ? user.getPoints() : 0;
        if (user != null) {
            LevelSyncUtil.syncFromTotalPoints(user);
        }

        return CodeSpeedStateResponse.builder()
                .authenticated(user != null)
                .highestUnlockedLevel(highestUnlocked)
                .completedCount(completionMap.size())
                .totalLevels(CodeSpeedCatalog.LEVELS.size())
                .totalXpEarned(totalXpEarned)
                .userPoints(userPoints)
                .userLevel(user != null && user.getLevel() != null ? user.getLevel() : 1)
                .userLevelXp(user != null && user.getLevelXp() != null ? user.getLevelXp() : 0)
                .levels(levelDtos)
                .build();
    }

    @Override
    @Transactional
    public CodeSpeedCompleteResponse completeLevel(CodeSpeedCompleteRequest request) {
        User user = getRequiredAuthenticatedUser();

        LevelDefinition def = CodeSpeedCatalog.getLevel(request.getLevelNumber());
        if (def == null) {
            throw new RuntimeException("Invalid Code Speed level: " + request.getLevelNumber());
        }

        if (def.levelNumber() > 1) {
            boolean previousCompleted = completionRepository
                    .findByUserAndLevelNumber(user, def.levelNumber() - 1)
                    .isPresent();
            if (!previousCompleted) {
                throw new RuntimeException(
                        "Complete Level " + (def.levelNumber() - 1) + " first to unlock Level " + def.levelNumber());
            }
        }

        String normalizedTyped = request.getTypedCode() == null
                ? ""
                : request.getTypedCode().replace("\r\n", "\n");
        if (!def.snippet().equals(normalizedTyped)) {
            throw new RuntimeException("Code snippet does not match target code.");
        }

        int elapsedSeconds = request.getElapsedSeconds();
        if (elapsedSeconds < 0 || elapsedSeconds > def.timeLimitSeconds()) {
            throw new RuntimeException("Time limit exceeded for Level " + def.levelNumber());
        }

        int timeLeftSeconds = Math.max(0, def.timeLimitSeconds() - elapsedSeconds);
        int wpm = Math.max(1, Math.min(350, request.getWpm()));
        int accuracy = Math.max(1, Math.min(100, request.getAccuracy()));

        CodeSpeedLevelCompletion existing = completionRepository
                .findByUserAndLevelNumber(user, def.levelNumber())
                .orElse(null);

        boolean firstTimeClear = existing == null;
        int xpEarned = 0;

        if (firstTimeClear) {
            xpEarned = def.xpReward();
            int currentPoints = user.getPoints() == null ? 0 : user.getPoints();
            user.setPoints(currentPoints + xpEarned);
            LevelSyncUtil.syncFromTotalPoints(user);
            userRepository.save(user);

            existing = CodeSpeedLevelCompletion.builder()
                    .user(user)
                    .levelNumber(def.levelNumber())
                    .bestWpm(wpm)
                    .bestAccuracy(accuracy)
                    .bestTimeLeftSeconds(timeLeftSeconds)
                    .xpAwarded(xpEarned)
                    .completedAt(LocalDateTime.now())
                    .build();
        } else {
            existing.setBestWpm(Math.max(existing.getBestWpm(), wpm));
            existing.setBestAccuracy(Math.max(existing.getBestAccuracy(), accuracy));
            existing.setBestTimeLeftSeconds(Math.max(existing.getBestTimeLeftSeconds(), timeLeftSeconds));
            existing.setCompletedAt(LocalDateTime.now());
            LevelSyncUtil.syncFromTotalPoints(user);
        }

        completionRepository.save(existing);

        int completedLevelsCount = completionRepository.findByUserOrderByLevelNumberAsc(user).size();
        int highestUnlocked = Math.min(CodeSpeedCatalog.LEVELS.size(), completedLevelsCount + 1);
        Integer unlockedNext = firstTimeClear && def.levelNumber() < CodeSpeedCatalog.LEVELS.size()
                ? def.levelNumber() + 1
                : null;

        return CodeSpeedCompleteResponse.builder()
                .levelNumber(def.levelNumber())
                .firstTimeClear(firstTimeClear)
                .xpEarned(xpEarned)
                .totalPoints(user.getPoints() == null ? 0 : user.getPoints())
                .userLevel(user.getLevel() == null ? 1 : user.getLevel())
                .userLevelXp(user.getLevelXp() == null ? 0 : user.getLevelXp())
                .highestUnlockedLevel(highestUnlocked)
                .unlockedNextLevel(unlockedNext)
                .bestWpm(existing.getBestWpm())
                .bestAccuracy(existing.getBestAccuracy())
                .bestTimeLeftSeconds(existing.getBestTimeLeftSeconds())
                .build();
    }
}
