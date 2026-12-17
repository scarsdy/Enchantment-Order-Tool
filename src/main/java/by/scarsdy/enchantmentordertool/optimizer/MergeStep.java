package by.scarsdy.enchantmentordertool.optimizer;

import java.util.Set;

public record MergeStep(
    int stepNumber,
    String leftLabel,
    String rightLabel,
    String resultLabel,
    boolean leftIsBook,
    boolean rightIsBook,
    Set<EnchantmentEntry> leftEnchants,
    Set<EnchantmentEntry> rightEnchants,
    int levelCost,
    int xpCost,
    int resultingWorkPenalty) {}
