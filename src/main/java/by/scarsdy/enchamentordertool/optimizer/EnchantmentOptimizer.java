package by.scarsdy.enchamentordertool.optimizer;

import by.scarsdy.enchamentordertool.data.EnchantmentData;
import by.scarsdy.enchamentordertool.data.EnchantmentData.EnchantDef;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Java port of iamcal/enchant-order's work.js optimizer.
 * Uses 64-bit enchantment bitmasks for fast memoization and pruning.
 */
public final class EnchantmentOptimizer {

	public static final int MAXIMUM_MERGE_LEVELS = 39;

	private record MemoKey(long combinedMask, int baseWork) {}

	private EnchantmentOptimizer() {}

	/**
	 * Exact Minecraft Java Edition XP required to reach {@code level} from 0.
	 */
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
		OptimizeMode mode
	) {
		return CompletableFuture.supplyAsync(() -> optimize(itemId, entries, mode));
	}

	public static OptimizationResult optimize(
		String itemId,
		List<EnchantmentEntry> entries,
		OptimizeMode mode
	) {
		if (entries == null || entries.isEmpty()) {
			return OptimizationResult.failure("Select at least one enchantment.");
		}

		boolean isBookMode = "book".equals(itemId);
		if (isBookMode && entries.size() < 2) {
			return OptimizationResult.failure("Select at least two enchantments to combine books.");
		}

		List<MergeNode> bookObjs = new ArrayList<>(entries.size());
		for (EnchantmentEntry entry : entries) {
			EnchantDef def = EnchantmentData.getEnchant(entry.id()).orElse(null);
			if (def == null) continue;
			int lvl = Math.max(1, Math.min(entry.level(), def.levelMax()));
			int value = lvl * def.weight();
			String label = def.displayName() + " " + EnchantmentData.toRoman(lvl);
			bookObjs.add(MergeNode.bookLeaf(def.mask(), value, label));
		}

		if (bookObjs.isEmpty()) {
			return OptimizationResult.failure("No valid enchantments selected.");
		}

		// Find most expensive book (same pre-pinning heuristic as work.js)
		int mostExpensiveIdx = findMostExpensiveIndex(bookObjs);
		MergeNode baseItem;
		if (isBookMode) {
			MergeNode chosen = bookObjs.remove(mostExpensiveIdx);
			baseItem = MergeNode.baseItem("book_base", chosen.enchantMask, chosen.value, chosen.leafLabel);
			mostExpensiveIdx = findMostExpensiveIndex(bookObjs);
		} else {
			String itemName = EnchantmentData.getItem(itemId)
				.map(EnchantmentData.ItemDef::displayName)
				.orElse(itemId);
			baseItem = MergeNode.baseItem("item", 0L, 0, itemName);
		}

		MergeNode firstBook = bookObjs.remove(mostExpensiveIdx);
		MergeNode mergedFirst = MergeNode.merge(baseItem, firstBook, MAXIMUM_MERGE_LEVELS);
		if (mergedFirst == null) {
			return OptimizationResult.failure("Too expensive! Base merge exceeds 39 levels.");
		}

		List<MergeNode> allNodes = new ArrayList<>(bookObjs);
		allNodes.add(mergedFirst);

		Map<Long, Map<Integer, MergeNode>> memo = new HashMap<>();
		Map<Integer, MergeNode> candidates = cheapestFromList(allNodes, memo);
		if (candidates.isEmpty()) {
			return OptimizationResult.failure("Too expensive! No valid order under 39 levels.");
		}

		MergeNode best = null;
		int bestScore = Integer.MAX_VALUE;
		for (MergeNode node : candidates.values()) {
			int score = (mode == OptimizeMode.LEAST_XP) ? node.totalXp : node.work;
			if (best == null || score < bestScore
				|| (score == bestScore && node.totalXp < best.totalXp)) {
				best = node;
				bestScore = score;
			}
		}

		if (best == null) {
			return OptimizationResult.failure("Too expensive! No valid order found.");
		}

		List<MergeStep> steps = new ArrayList<>();
		flattenSteps(best, steps);

		int totalLevels = 0;
		for (MergeStep s : steps) {
			totalLevels += s.levelCost();
		}
		int totalXpAllAtOnce = experience(totalLevels);

		return new OptimizationResult(
			true,
			null,
			steps,
			totalLevels,
			best.totalXp,
			totalXpAllAtOnce,
			best.priorWorkPenalty()
		);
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

	private static long combinedMask(List<MergeNode> items) {
		long mask = 0L;
		for (MergeNode n : items) {
			mask |= n.enchantMask;
		}
		return mask;
	}

	private static Map<Integer, MergeNode> cheapestFromList(
		List<MergeNode> items,
		Map<Long, Map<Integer, MergeNode>> memo
	) {
		int count = items.size();
		if (count == 0) return Collections.emptyMap();
		if (count == 1) {
			MergeNode only = items.getFirst();
			return Map.of(only.work, only);
		}

		// Build memo key combining mask + whether any node is the base item
		boolean hasBase = false;
		for (MergeNode n : items) {
			if (!"book".equals(n.namespace)) {
				hasBase = true;
				break;
			}
		}
		long key = combinedMask(items) ^ (hasBase ? Long.MIN_VALUE : 0L);
		// Include base work only when base item is already merged (work > 0)
		for (MergeNode n : items) {
			if (!"book".equals(n.namespace) && n.work > 0) {
				key ^= ((long) n.work << 56);
			}
		}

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
		List<MergeNode> items,
		Map<Long, Map<Integer, MergeNode>> memo
	) {
		int n = items.size();
		int maxLeftSize = n / 2;
		Map<Integer, MergeNode> bestByWork = new HashMap<>();

		int totalSubsets = 1 << n;
		for (int subset = 1; subset < totalSubsets - 1; subset++) {
			int leftSize = Integer.bitCount(subset);
			if (leftSize > maxLeftSize) continue;
			// Break symmetry when n is even and leftSize == rightSize
			if (leftSize == n - leftSize && (subset & 1) == 0) continue;

			List<MergeNode> leftList = new ArrayList<>(leftSize);
			List<MergeNode> rightList = new ArrayList<>(n - leftSize);
			for (int i = 0; i < n; i++) {
				if ((subset & (1 << i)) != 0) {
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
	 * Matches removeExpensiveCandidatesFromDictionary from work.js:
	 * iterates ascending by work count and keeps only strictly improving value candidates.
	 */
	private static Map<Integer, MergeNode> pruneCandidates(Map<Integer, MergeNode> dict) {
		if (dict.size() <= 1) return dict;
		List<Integer> works = new ArrayList<>(dict.keySet());
		Collections.sort(works);
		Map<Integer, MergeNode> pruned = new LinkedHashMap<>();
		int bestValueSeen = Integer.MAX_VALUE;
		for (int w : works) {
			MergeNode node = dict.get(w);
			if (node.value < bestValueSeen) {
				pruned.put(w, node);
				bestValueSeen = node.value;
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
		boolean leftIsBook = "book".equals(node.left.namespace) || "book_base".equals(node.left.namespace);
		boolean rightIsBook = "book".equals(node.right.namespace) || "book_base".equals(node.right.namespace);

		out.add(new MergeStep(
			out.size() + 1,
			leftLabel,
			rightLabel,
			resultLabel,
			leftIsBook,
			rightIsBook,
			node.stepCost,
			node.stepXp,
			node.priorWorkPenalty()
		));
	}
}
