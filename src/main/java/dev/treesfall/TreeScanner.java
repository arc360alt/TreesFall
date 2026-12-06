package dev.treesfall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds the logs (from the chopped log upward) and the leaves that belong to them. */
public final class TreeScanner {
	/** Hard cap on leaves gathered, so a forest canopy can't make one scan explode. */
	private static final int MAX_LEAVES = 6000;
	/** Leaves without a DISTANCE property (some modded leaves) are taken up to this far from a log. */
	private static final int FALLBACK_LEAF_RANGE = 4;

	public record Tree(List<BlockPos> logs, List<BlockPos> leaves, boolean tooBig) {}

	private TreeScanner() {}

	public static Tree scan(ServerLevel level, BlockPos origin, int maxLogs) {
		int minY = origin.getY();
		Set<BlockPos> logs = new LinkedHashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		logs.add(origin);
		queue.add(origin);

		// Logs: 26-way connectivity so diagonal branches (acacia, dark oak, etc.) are included.
		while (!queue.isEmpty()) {
			BlockPos pos = queue.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) continue;
						BlockPos next = pos.offset(dx, dy, dz);
						if (next.getY() < minY || logs.contains(next)) continue;
						if (!level.isLoaded(next) || !level.getBlockState(next).is(BlockTags.LOGS)) continue;
						logs.add(next);
						if (logs.size() > maxLogs) return new Tree(List.copyOf(logs), List.of(), true);
						queue.add(next);
					}
				}
			}
		}

		// Leaves: walk outward from the logs. A leaf belongs to this tree unless its DISTANCE says some
		// other log is closer than ours. (Worldgen often stores DISTANCE too high, never too low, so
		// "depth <= DISTANCE" rather than an exact match.)
		Map<BlockPos, Integer> depth = new HashMap<>();
		List<BlockPos> leaves = new ArrayList<>();
		Set<BlockPos> visited = new HashSet<>(logs);
		ArrayDeque<BlockPos> frontier = new ArrayDeque<>(logs);
		for (BlockPos log : logs) depth.put(log, 0);

		while (!frontier.isEmpty() && leaves.size() < MAX_LEAVES) {
			BlockPos pos = frontier.poll();
			int d = depth.get(pos) + 1;
			for (Direction dir : Direction.values()) {
				BlockPos next = pos.relative(dir);
				if (!visited.add(next) || !level.isLoaded(next)) continue;
				BlockState state = level.getBlockState(next);
				if (!isNaturalLeaf(state) || !belongsAtDepth(state, d)) continue;
				leaves.add(next);
				depth.put(next, d);
				frontier.add(next);
			}
		}

		return new Tree(List.copyOf(logs), leaves, false);
	}

	public static boolean isNaturalLeaf(BlockState state) {
		if (!state.is(BlockTags.LEAVES)) return false;
		return !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT);
	}

	private static boolean belongsAtDepth(BlockState state, int depth) {
		if (state.hasProperty(LeavesBlock.DISTANCE)) {
			return depth <= state.getValue(LeavesBlock.DISTANCE);
		}
		return depth <= FALLBACK_LEAF_RANGE;
	}
}
