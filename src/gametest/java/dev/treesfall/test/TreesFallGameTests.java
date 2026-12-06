package dev.treesfall.test;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TreesFallGameTests {
	private static final int TRUNK_X = 4, TRUNK_Z = 4;

	/** Builds an oak tree: dirt at y=0, logs at y=1..top, leaves with correct DISTANCE values. */
	private static void buildTree(GameTestHelper h, int top, boolean persistentLeaves) {
		buildTrees(h, top, persistentLeaves, TRUNK_X);
	}

	/** One or more trees in a row along x; leaf DISTANCE is computed against all their logs. */
	private static void buildTrees(GameTestHelper h, int top, boolean persistentLeaves, int... trunkXs) {
		for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) h.setBlock(x, 0, z, Blocks.DIRT);
		Map<BlockPos, Integer> dist = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (int tx : trunkXs) {
			for (int y = 1; y <= top; y++) {
				h.setBlock(tx, y, TRUNK_Z, Blocks.OAK_LOG);
				BlockPos p = new BlockPos(tx, y, TRUNK_Z);
				dist.put(p, 0);
				queue.add(p);
			}
		}
		while (!queue.isEmpty()) {
			BlockPos p = queue.poll();
			for (Direction d : Direction.values()) {
				BlockPos n = p.relative(d);
				if (dist.containsKey(n) || !inCanopy(n, top, trunkXs)) continue;
				dist.put(n, dist.get(p) + 1);
				queue.add(n);
			}
		}
		dist.forEach((p, d) -> {
			if (d == 0) return;
			BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState()
					.setValue(LeavesBlock.DISTANCE, Math.min(d, 7))
					.setValue(LeavesBlock.PERSISTENT, persistentLeaves);
			h.setBlock(p, leaf);
		});
	}

	private static boolean inCanopy(BlockPos p, int top, int... trunkXs) {
		for (int tx : trunkXs) if (inCanopy(p, top, tx)) return true;
		return false;
	}

	private static boolean inCanopy(BlockPos p, int top, int trunkX) {
		if (p.getX() < 0 || p.getX() > 8) return false;
		int dx = Math.abs(p.getX() - trunkX), dz = Math.abs(p.getZ() - TRUNK_Z), y = p.getY();
		if (y == top - 1 || y == top - 2) return dx <= 2 && dz <= 2;
		if (y == top || y == top + 1) return dx <= 1 && dz <= 1;
		return false;
	}

	private static Player lumberjack(GameTestHelper h, int axeDamage) {
		Player player = h.makeMockPlayer(GameType.SURVIVAL);
		BlockPos stand = h.absolutePos(new BlockPos(TRUNK_X, 1, 1));
		player.snapTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 0, 0);
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		axe.setDamageValue(axeDamage);
		player.setItemInHand(InteractionHand.MAIN_HAND, axe);
		return player;
	}

	/** Fires the same event the server fires when a player breaks a block. */
	private static boolean chop(GameTestHelper h, Player player, int y) {
		BlockPos abs = h.absolutePos(new BlockPos(TRUNK_X, y, TRUNK_Z));
		BlockState state = h.getLevel().getBlockState(abs);
		return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(h.getLevel(), player, abs, state, null);
	}

	private static int count(List<ItemEntity> items, net.minecraft.world.item.Item item) {
		return items.stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
	}

	@GameTest(maxTicks = 200, skyAccess = true)
	public void fellsTreeAndDropsEverything(GameTestHelper h) {
		buildTree(h, 6, false);
		Player player = lumberjack(h, 0);
		if (chop(h, player, 2)) throw h.assertionException(Component.literal("vanilla break was not cancelled"));

		// Logs from the chopped one up are gone at once; the stump below stays.
		h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(TRUNK_X, 1, TRUNK_Z));
		for (int y = 2; y <= 6; y++) h.assertBlockPresent(Blocks.AIR, new BlockPos(TRUNK_X, y, TRUNK_Z));
		h.assertBlockPresent(Blocks.AIR, new BlockPos(TRUNK_X, 5, TRUNK_Z + 2));
		h.assertValueEqual(player.getMainHandItem().getDamageValue(), 5, Component.literal("axe damage (5 logs)"));

		List<Display.BlockDisplay> displays = h.getEntities(EntityTypes.BLOCK_DISPLAY);
		if (displays.size() < 5) throw h.assertionException(Component.literal("expected falling displays, got " + displays.size()));

		h.runAfterDelay(70, () -> {
			h.assertValueEqual(h.getEntities(EntityTypes.BLOCK_DISPLAY).size(), 0, Component.literal("displays left after landing"));
			List<ItemEntity> items = h.getEntities(EntityTypes.ITEM, new BlockPos(TRUNK_X, 1, TRUNK_Z), 16);
			h.assertValueEqual(count(items, Items.OAK_LOG), 5, Component.literal("oak logs dropped"));
			boolean sapling = items.stream().anyMatch(e -> e.getItem().is(ItemTags.SAPLINGS));
			if (!sapling) throw h.assertionException(Component.literal("no sapling dropped"));
			// Tree fell south (away from the player at z=1), so the logs land at z > trunk.
			double avgZ = items.stream().filter(e -> e.getItem().is(Items.OAK_LOG))
					.mapToDouble(e -> e.getZ()).average().orElse(0);
			if (avgZ <= h.absolutePos(new BlockPos(TRUNK_X, 1, TRUNK_Z)).getZ() + 1) {
				throw h.assertionException(Component.literal("logs did not land in the fall direction, avg z " + avgZ));
			}
			h.succeed();
		});
	}

	@GameTest(maxTicks = 20, skyAccess = true)
	public void lowDurabilityChopsOneLog(GameTestHelper h) {
		buildTree(h, 6, false);
		// Iron axe max 250: leave 4 durability for a 5-log fell (needs 6 with tool protection).
		Player player = lumberjack(h, 246);
		if (!chop(h, player, 2)) throw h.assertionException(Component.literal("tree fell despite low durability"));
		h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(TRUNK_X, 6, TRUNK_Z));
		h.assertValueEqual(player.getMainHandItem().getDamageValue(), 246, Component.literal("axe damage"));
		h.succeed();
	}

	@GameTest(maxTicks = 20, skyAccess = true)
	public void twoLogTreeDoesNotFall(GameTestHelper h) {
		buildTree(h, 3, false);
		if (!chop(h, lumberjack(h, 0), 2)) throw h.assertionException(Component.literal("2-log tree fell"));
		h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(TRUNK_X, 3, TRUNK_Z));
		h.succeed();
	}

	@GameTest(maxTicks = 20, skyAccess = true)
	public void playerBuiltLeavesAreSafe(GameTestHelper h) {
		buildTree(h, 6, true);
		if (!chop(h, lumberjack(h, 0), 2)) throw h.assertionException(Component.literal("build with placed leaves fell"));
		h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(TRUNK_X, 6, TRUNK_Z));
		h.succeed();
	}

	@GameTest(maxTicks = 20, skyAccess = true)
	public void neighbourTreeKeepsItsLeaves(GameTestHelper h) {
		// Trunks 3 apart at x=2 and x=5: canopies (radius 2) touch and interlock.
		buildTrees(h, 6, false, 2, 5);
		Player player = lumberjack(h, 0);
		BlockPos abs = h.absolutePos(new BlockPos(2, 2, TRUNK_Z));
		PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(h.getLevel(), player, abs, h.getLevel().getBlockState(abs), null);
		h.assertBlockPresent(Blocks.AIR, new BlockPos(2, 6, TRUNK_Z));
		h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(5, 6, TRUNK_Z));
		// Every leaf one block from the standing trunk (x=4 and x=6) must survive.
		for (int y = 4; y <= 5; y++) {
			h.assertBlockPresent(Blocks.OAK_LEAVES, new BlockPos(4, y, TRUNK_Z));
			h.assertBlockPresent(Blocks.OAK_LEAVES, new BlockPos(6, y, TRUNK_Z));
		}
		// The leaf midway between them (x=3 is 1 from the felled trunk, 2 from the other) goes.
		h.assertBlockPresent(Blocks.AIR, new BlockPos(3, 5, TRUNK_Z));
		h.succeed();
	}

	@GameTest(maxTicks = 20, skyAccess = true)
	public void noAxeNoFell(GameTestHelper h) {
		buildTree(h, 6, false);
		Player player = lumberjack(h, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		if (!chop(h, player, 2)) throw h.assertionException(Component.literal("tree fell without an axe"));
		h.succeed();
	}
}
