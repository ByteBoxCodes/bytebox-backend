package com.byteboxcodes.byteboxbackend.service.impl;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class CodeSpeedCatalog {

    private CodeSpeedCatalog() {
    }

    public record LevelDefinition(
            int levelNumber,
            String title,
            String difficulty,
            String language,
            int timeLimitSeconds,
            int xpReward,
            String snippet) {
    }

    public static final List<LevelDefinition> LEVELS = List.of(
            new LevelDefinition(
                    1,
                    "Hello World",
                    "Beginner",
                    "Python",
                    35,
                    10,
                    "print(\"Hello, ByteBox!\")"),
            new LevelDefinition(
                    2,
                    "Swap Two Variables",
                    "Beginner",
                    "Python",
                    40,
                    15,
                    "a, b = 10, 25\na, b = b, a\nprint(a, b)"),
            new LevelDefinition(
                    3,
                    "Even or Odd Check",
                    "Easy",
                    "JavaScript",
                    45,
                    20,
                    "function isEven(n) {\n  return n % 2 === 0;\n}"),
            new LevelDefinition(
                    4,
                    "Array Sum Loop",
                    "Easy",
                    "C++",
                    55,
                    25,
                    "int sum = 0;\nfor (int x : nums) {\n    sum += x;\n}\nreturn sum;"),
            new LevelDefinition(
                    5,
                    "Reverse String",
                    "Medium",
                    "Java",
                    60,
                    30,
                    "StringBuilder rev = new StringBuilder();\nfor (int i = s.length() - 1; i >= 0; i--) {\n    rev.append(s.charAt(i));\n}"),
            new LevelDefinition(
                    6,
                    "Binary Search Core",
                    "Medium",
                    "C++",
                    70,
                    40,
                    "int l = 0, r = n - 1;\nwhile (l <= r) {\n    int mid = l + (r - l) / 2;\n    if (arr[mid] == target) return mid;\n    if (arr[mid] < target) l = mid + 1;\n    else r = mid - 1;\n}"),
            new LevelDefinition(
                    7,
                    "Two Sum HashMap",
                    "Hard",
                    "Java",
                    75,
                    50,
                    "Map<Integer, Integer> seen = new HashMap<>();\nfor (int i = 0; i < nums.length; i++) {\n    int need = target - nums[i];\n    if (seen.containsKey(need)) {\n        return new int[]{seen.get(need), i};\n    }\n    seen.put(nums[i], i);\n}"),
            new LevelDefinition(
                    8,
                    "QuickSort Partition",
                    "Master",
                    "Python",
                    85,
                    65,
                    "def partition(arr, low, high):\n    pivot = arr[high]\n    i = low - 1\n    for j in range(low, high):\n        if arr[j] <= pivot:\n            i += 1\n            arr[i], arr[j] = arr[j], arr[i]\n    arr[i + 1], arr[high] = arr[high], arr[i + 1]\n    return i + 1"));

    private static final Map<Integer, LevelDefinition> BY_NUMBER = LEVELS.stream()
            .collect(Collectors.toMap(LevelDefinition::levelNumber, Function.identity()));

    public static LevelDefinition getLevel(int levelNumber) {
        return BY_NUMBER.get(levelNumber);
    }
}
