package com.byteboxcodes.byteboxbackend.util;

import com.byteboxcodes.byteboxbackend.entity.User;

public final class LevelSyncUtil {

    private LevelSyncUtil() {
    }

    /**
     * Reconciles a user's {@code level} and {@code levelXp} from total {@code points}
     * using the backend progression curve (10 + level * 3 XP per level).
     *
     * @return true if the user entity was modified
     */
    public static boolean syncFromTotalPoints(User user) {
        int totalPoints = user.getPoints() == null ? 0 : Math.max(0, user.getPoints());
        int expectedLevel = 1;
        int remainingXp = totalPoints;

        while (true) {
            int requiredXp = 10 + (expectedLevel * 3);
            if (remainingXp >= requiredXp) {
                remainingXp -= requiredXp;
                expectedLevel++;
            } else {
                break;
            }
        }

        boolean changed = user.getLevel() == null
                || user.getLevel() != expectedLevel
                || user.getLevelXp() == null
                || user.getLevelXp() != remainingXp;

        if (changed) {
            user.setLevel(expectedLevel);
            user.setLevelXp(remainingXp);
        }
        return changed;
    }
}
