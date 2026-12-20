package by.scarsdy.enchantmentordertool.optimizer;

import by.scarsdy.enchantmentordertool.data.EnchantmentData;
import by.scarsdy.enchantmentordertool.data.EnchantmentData.EnchantDef;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Java port of iamcal/enchant-order's work.js optimizer. Uses 64-bit enchantment bitmasks for fast
 * memoization and pruning.
 */
public final class EnchantmentOptimizer {

  public static final int MAXIMUM_MERGE_LEVELS = 39;

  private record MemoKey(
      long combinedMask,
      long bookMask,
      long baseMask,
      int itemCount,
      boolean hasBase,
      int baseWork,
      int baseTotalXp) {}

  /**
   * The exact partition search grows exponentially (approximately O(3^n)). Keep the upper bound
   * explicit so the opt-in "allow many" setting cannot accidentally freeze the client or overflow
   * subset arithmetic.
   */
  public static final int MAXIMUM_EXACT_ENCHANTMENTS = 14;

  private EnchantmentOptimizer() {}

  /** Exact XP required to reach {@code level} from 0. */
  public static int experience(int level) {
    if (level <= 0) return 0;
    if (level <= 16) {
      return level * level + 6 * level;
    } else if (level <= 31) {
      return (int) Math.round(2.5 * level * level - 40.5 * level + 360.0);
    } else {
      return (int) Math.round(4.5 * level * level - 162.5 * level + 2220.0);
    }
  }

  public static CompletableFuture<OptimizationResult> optimizeAsync(
      String itemId,
      List<EnchantmentEntry> entries,
      OptimizeMode mode,
      int initialWork,
      List<EnchantmentEntry> baseEnchants) {
    return optimizeAsync(itemId, entries, mode, initialWork, baseEnchants, Map.of());
  }

  public static CompletableFuture<OptimizationResult> optimizeAsync(
      String itemId,
      List<EnchantmentEntry> entries,
      OptimizeMode mode,
      int initialWork,
      List<EnchantmentEntry> baseEnchants,
      Map<String, Integer> bookInitialWorks) {
    List<EnchantmentEntry> snapshot =
        entries == null ? null : Collections.unmodifiableList(new ArrayList<>(entries));
    List<EnchantmentEntry> baseSnapshot =
        baseEnchants == null
            ? List.of()
            : Collections.unmodifiableList(new ArrayList<>(baseEnchants));
    Map<String, Integer> bookWorksSnapshot =
        bookInitialWorks == null ? Map.of() : Map.copyOf(bookInitialWorks);
    return CompletableFuture.supplyAsync(
        () -> optimize(itemId, snapshot, mode, initialWork, baseSnapshot, bookWorksSnapshot));
  }

  public static OptimizationResult optimize(
      String itemId,
      List<EnchantmentEntry> entries,
      OptimizeMode mode,
      int initialWork,
      List<EnchantmentEntry> baseEnchants) {
    return optimize(itemId, entries, mode, initialWork, baseEnchants, Map.of());
  }

  public static OptimizationResult optimize(
      String itemId,
      List<EnchantmentEntry> entries,
      OptimizeMode mode,
      int initialWork,
      List<EnchantmentEntry> baseEnchants,
      Map<String, Integer> bookInitialWorks) {
    if (entries == null || entries.isEmpty()) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.no_enchantments");
    }
    if (entries.size() > MAXIMUM_EXACT_ENCHANTMENTS) {
      return OptimizationResult.failure(
          "gui.enchantment-order-tool.maximum_limit", MAXIMUM_EXACT_ENCHANTMENTS);
    }

    if (itemId == null || itemId.isBlank()) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.no_target_item");
    }

    boolean isBookMode = "book".equals(itemId);
    mode = mode == null ? OptimizeMode.LEAST_XP : mode;
    if (isBookMode && entries.size() < 2) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.book_requires_two");
    }

    List<MergeNode> bookObjs = new ArrayList<>(entries.size());
    Set<String> seenEnchantments = new HashSet<>();
    boolean anyBookHasWork = false;
    for (EnchantmentEntry entry : entries) {
      if (entry == null || entry.id() == null || entry.id().isBlank()) {
        return OptimizationResult.failure("gui.enchantment-order-tool.error.invalid_enchantment");
      }
      if (!seenEnchantments.add(entry.id())) {
        return OptimizationResult.failure("gui.enchantment-order-tool.error.duplicate_enchantment");
      }
      EnchantDef def = EnchantmentData.getEnchant(entry.id()).orElse(null);
      if (def == null) {
        return OptimizationResult.failure(
            "gui.enchantment-order-tool.error.unknown_enchantment", entry.id());
      }
      int lvl = Math.max(1, Math.min(entry.level(), def.levelMax()));
      int value = lvl * def.weight();
      String label = def.localizedName() + " " + EnchantmentData.toRoman(lvl);
      int bookWork =
          bookInitialWorks == null ? 0 : Math.max(0, bookInitialWorks.getOrDefault(def.id(), 0));
      if (bookWork > 0) {
        anyBookHasWork = true;
      }
      bookObjs.add(
          MergeNode.bookLeaf(
              def.mask(), value, label, Set.of(new EnchantmentEntry(def.id(), lvl)), bookWork));
    }

    if (bookObjs.isEmpty()) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.no_valid_enchantments");
    }

    int safeInitialWork = isBookMode ? 0 : Math.max(0, initialWork);
    List<MergeNode> allNodes = new ArrayList<>(bookObjs.size() + 1);

    if (isBookMode) {
      if (anyBookHasWork) {
        allNodes.addAll(bookObjs);
      } else {
        int mostExpensiveIdx = findMostExpensiveIndex(bookObjs);
        MergeNode chosen = bookObjs.remove(mostExpensiveIdx);
        MergeNode baseItem =
            MergeNode.baseItem(
                "book_base",
                chosen.enchantMask,
                chosen.value,
                chosen.leafLabel,
                chosen.enchantments);
        mostExpensiveIdx = findMostExpensiveIndex(bookObjs);
        MergeNode firstBook = bookObjs.remove(mostExpensiveIdx);
        MergeNode mergedFirst = MergeNode.merge(baseItem, firstBook, MAXIMUM_MERGE_LEVELS);
        if (mergedFirst == null) {
          return OptimizationResult.failure("gui.enchantment-order-tool.error.too_expensive_base");
        }
        allNodes.addAll(bookObjs);
        allNodes.add(mergedFirst);
      }
    } else {
      long baseMask = 0L;
      int baseValue = 0;
      Set<EnchantmentEntry> baseSet = new LinkedHashSet<>();
      if (baseEnchants != null) {
        for (EnchantmentEntry existing : baseEnchants) {
          EnchantDef def = EnchantmentData.getEnchant(existing.id()).orElse(null);
          if (def == null) continue;
          int lvl = Math.max(1, Math.min(existing.level(), def.levelMax()));
          baseMask |= def.mask();
          baseValue += lvl * def.weight();
          baseSet.add(new EnchantmentEntry(def.id(), lvl));
        }
      }
      String itemName =
          EnchantmentData.getItem(itemId)
              .map(EnchantmentData.ItemDef::localizedName)
              .orElse(itemId);
      if (!baseSet.isEmpty()) {
        List<String> existingLabels = new ArrayList<>(baseSet.size());
        for (EnchantmentEntry existing : baseSet) {
          EnchantDef def = EnchantmentData.getEnchant(existing.id()).orElse(null);
          if (def == null) continue;
          existingLabels.add(def.localizedName() + " " + EnchantmentData.toRoman(existing.level()));
        }
        if (!existingLabels.isEmpty()) {
          itemName = itemName + " (" + String.join(", ", existingLabels) + ")";
        }
      }
      MergeNode baseItem =
          MergeNode.baseItem("item", baseMask, baseValue, itemName, baseSet, safeInitialWork);

      if (safeInitialWork > 0 || anyBookHasWork) {
        // Skip pre-pinning when the base item or any book already has prior work.
        allNodes.addAll(bookObjs);
        allNodes.add(baseItem);
      } else {
        int mostExpensiveIdx = findMostExpensiveIndex(bookObjs);
        MergeNode firstBook = bookObjs.remove(mostExpensiveIdx);
        MergeNode mergedFirst = MergeNode.merge(baseItem, firstBook, MAXIMUM_MERGE_LEVELS);
        if (mergedFirst == null) {
          return OptimizationResult.failure("gui.enchantment-order-tool.error.too_expensive_base");
        }
        allNodes.addAll(bookObjs);
        allNodes.add(mergedFirst);
      }
    }

    Map<MemoKey, Map<Integer, MergeNode>> memo = new HashMap<>();
    Map<Integer, MergeNode> candidates = cheapestFromList(allNodes, memo);
    if (candidates.isEmpty()) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.too_expensive_order");
    }

    MergeNode best = null;
    int bestScore = Integer.MAX_VALUE;
    for (MergeNode node : candidates.values()) {
      int score = (mode == OptimizeMode.LEAST_XP) ? node.totalXp : node.work;
      if (best == null
          || score < bestScore
          || (score == bestScore && node.totalXp < best.totalXp)) {
        best = node;
        bestScore = score;
      }
    }

    if (best == null) {
      return OptimizationResult.failure("gui.enchantment-order-tool.error.no_order_found");
    }

    List<MergeStep> steps = new ArrayList<>();
    flattenSteps(best, steps);

    int totalLevels = 0;
    for (MergeStep s : steps) {
      totalLevels += s.levelCost();
    }
    int totalXpAllAtOnce = experience(totalLevels);

    return new OptimizationResult(
        true, null, steps, totalLevels, best.totalXp, totalXpAllAtOnce, best.priorWorkPenalty());
  }

  private static int findMostExpensiveIndex(List<MergeNode> list) {
    int best = 0;
    for (int i = 1; i < list.size(); i++) {
      if (list.get(i).value > list.get(best).value) {
        best = i;
      }
    }
    return best;
  }

  private static MemoKey memoKey(List<MergeNode> items) {
    long combined = 0L;
    long bookMask = 0L;
    long baseMask = 0L;
    int baseWork = -1;
    int baseTotalXp = -1;
    boolean hasBase = false;
    for (MergeNode node : items) {
      combined |= node.enchantMask;
      if (!"book".equals(node.namespace)) {
        hasBase = true;
        baseMask |= node.enchantMask;
        baseWork = node.work;
        baseTotalXp = node.totalXp;
      } else {
        bookMask |= node.enchantMask;
      }
    }
    return new MemoKey(combined, bookMask, baseMask, items.size(), hasBase, baseWork, baseTotalXp);
  }

  private static Map<Integer, MergeNode> cheapestFromList(
      List<MergeNode> items, Map<MemoKey, Map<Integer, MergeNode>> memo) {
    int count = items.size();
    if (count == 0) return Collections.emptyMap();
    if (count == 1) {
      MergeNode only = items.getFirst();
      return Map.of(only.work, only);
    }

    // The base mask matters: the same combined set can have different books
    // already attached to the target, which changes merge costs and order.
    MemoKey key = memoKey(items);
    Map<Integer, MergeNode> cached = memo.get(key);
    if (cached != null) return cached;

    Map<Integer, MergeNode> result;
    if (count == 2) {
      result = cheapestFromTwo(items.get(0), items.get(1));
    } else {
      result = cheapestFromN(items, memo);
    }

    Map<Integer, MergeNode> pruned = pruneCandidates(result);
    memo.put(key, pruned);
    return pruned;
  }

  private static Map<Integer, MergeNode> cheapestFromTwo(MergeNode a, MergeNode b) {
    Map<Integer, MergeNode> out = new HashMap<>(2);
    boolean aIsBase = !"book".equals(a.namespace);
    boolean bIsBase = !"book".equals(b.namespace);

    if (aIsBase && !bIsBase) {
      MergeNode m = MergeNode.merge(a, b, MAXIMUM_MERGE_LEVELS);
      if (m != null) out.put(m.work, m);
    } else if (bIsBase && !aIsBase) {
      MergeNode m = MergeNode.merge(b, a, MAXIMUM_MERGE_LEVELS);
      if (m != null) out.put(m.work, m);
    } else {
      insertIfBetter(out, MergeNode.merge(a, b, MAXIMUM_MERGE_LEVELS));
      insertIfBetter(out, MergeNode.merge(b, a, MAXIMUM_MERGE_LEVELS));
    }
    return out;
  }

  private static Map<Integer, MergeNode> cheapestFromN(
      List<MergeNode> items, Map<MemoKey, Map<Integer, MergeNode>> memo) {
    int n = items.size();
    int maxLeftSize = n / 2;
    Map<Integer, MergeNode> bestByWork = new HashMap<>();

    long totalSubsets = 1L << n;
    for (long subset = 1L; subset < totalSubsets - 1L; subset++) {
      int leftSize = Long.bitCount(subset);
      if (leftSize > maxLeftSize) continue;
      // Break symmetry when n is even and leftSize == rightSize
      if (leftSize == n - leftSize && (subset & 1) == 0) continue;

      List<MergeNode> leftList = new ArrayList<>(leftSize);
      List<MergeNode> rightList = new ArrayList<>(n - leftSize);
      for (int i = 0; i < n; i++) {
        if ((subset & (1L << i)) != 0L) {
          leftList.add(items.get(i));
        } else {
          rightList.add(items.get(i));
        }
      }

      Map<Integer, MergeNode> leftDict = cheapestFromList(leftList, memo);
      if (leftDict.isEmpty()) continue;
      Map<Integer, MergeNode> rightDict = cheapestFromList(rightList, memo);
      if (rightDict.isEmpty()) continue;

      for (MergeNode lNode : leftDict.values()) {
        for (MergeNode rNode : rightDict.values()) {
          boolean lBase = !"book".equals(lNode.namespace);
          boolean rBase = !"book".equals(rNode.namespace);
          if (lBase && !rBase) {
            insertIfBetter(bestByWork, MergeNode.merge(lNode, rNode, MAXIMUM_MERGE_LEVELS));
          } else if (rBase && !lBase) {
            insertIfBetter(bestByWork, MergeNode.merge(rNode, lNode, MAXIMUM_MERGE_LEVELS));
          } else {
            insertIfBetter(bestByWork, MergeNode.merge(lNode, rNode, MAXIMUM_MERGE_LEVELS));
            insertIfBetter(bestByWork, MergeNode.merge(rNode, lNode, MAXIMUM_MERGE_LEVELS));
          }
        }
      }
    }
    return bestByWork;
  }

  private static void insertIfBetter(Map<Integer, MergeNode> map, MergeNode candidate) {
    if (candidate == null) return;
    MergeNode existing = map.get(candidate.work);
    if (existing == null
        || candidate.value < existing.value
        || (candidate.value == existing.value && candidate.totalXp < existing.totalXp)) {
      map.put(candidate.work, candidate);
    }
  }

  /**
   * Iterates ascending by work count and keeps only candidates with strictly lower cumulative XP.
   * For the same subset of nodes, a higher work count is only useful in LEAST_XP mode.
   */
  private static Map<Integer, MergeNode> pruneCandidates(Map<Integer, MergeNode> dict) {
    if (dict.size() <= 1) {
      return dict;
    }

    List<Integer> works = new ArrayList<>(dict.keySet());
    Collections.sort(works);

    Map<Integer, MergeNode> pruned = new LinkedHashMap<>();
    int bestXpSeen = Integer.MAX_VALUE;
    for (int work : works) {
      MergeNode node = dict.get(work);
      // For the same enchantment subset, node.value is constant; a higher work count is only
      // worth keeping when it strictly lowers cumulative XP (used by LEAST_XP mode).
      if (node.totalXp < bestXpSeen) {
        pruned.put(work, node);
        bestXpSeen = node.totalXp;
      }
    }
    return pruned;
  }

  private static void flattenSteps(MergeNode node, List<MergeStep> out) {
    if (node == null || node.isLeaf()) return;
    flattenSteps(node.left, out);
    flattenSteps(node.right, out);

    String leftLabel = node.left.describeCompact();
    String rightLabel = node.right.describeCompact();
    String resultLabel = node.describeCompact();
    boolean leftIsBook =
        "book".equals(node.left.namespace) || "book_base".equals(node.left.namespace);
    boolean rightIsBook =
        "book".equals(node.right.namespace) || "book_base".equals(node.right.namespace);

    out.add(
        new MergeStep(
            out.size() + 1,
            leftLabel,
            rightLabel,
            resultLabel,
            leftIsBook,
            rightIsBook,
            node.left.enchantments,
            node.right.enchantments,
            node.stepCost,
            node.stepXp,
            node.priorWorkPenalty()));
  }
}
