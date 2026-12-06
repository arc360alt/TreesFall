package dev.treesfall;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class TreesFall implements ModInitializer {
	public static final String MOD_ID = "treesfall";
	public static final Logger LOGGER = LoggerFactory.getLogger("TreesFall");

	public static final Identifier TREE_FALL_ID = Identifier.fromNamespaceAndPath(MOD_ID, "tree_fall");
	public static final SoundEvent TREE_FALL_SOUND = SoundEvent.createFixedRangeEvent(TREE_FALL_ID, 48f);

	/** Re-rolls of a leaf loot table when hunting for a guaranteed sapling. */
	private static final int SAPLING_ROLLS = 200;

	private static final List<FallingTree> FALLING = new ArrayList<>();

	@Override
	public void onInitialize() {
		TreesFallConfig.load();
		Registry.register(BuiltInRegistries.SOUND_EVENT, TREE_FALL_ID, TREE_FALL_SOUND);

		PlayerBlockBreakEvents.BEFORE.register(TreesFall::beforeBreak);

		ServerTickEvents.END_SERVER_TICK.register(server -> FALLING.removeIf(FallingTree::tick));

		// Never leave a tree hanging in mid-air: finish everything when the server stops.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (Iterator<FallingTree> it = FALLING.iterator(); it.hasNext(); ) {
				it.next().land();
				it.remove();
			}
		});

		// Leftover display entities from a crash mid-fall are removed when their chunk loads.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Display.BlockDisplay && entity.entityTags().contains(FallingTree.ENTITY_TAG)
					&& !FallingTree.isLive(entity.getUUID())) {
				entity.discard();
			}
		});
	}

	/** @return false to cancel vanilla breaking because we handled the whole tree ourselves. */
	private static boolean beforeBreak(Level world, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
		TreesFallConfig config = TreesFallConfig.get();
		if (!(world instanceof ServerLevel level) || !config.enabled || !state.is(BlockTags.LOGS)) return true;
		if (config.sneakToDisable && player.isShiftKeyDown()) return true;

		ItemStack tool = player.getMainHandItem();
		if (config.requireAxe && !tool.is(ItemTags.AXES)) return true;

		TreeScanner.Tree tree = TreeScanner.scan(level, pos, config.maxLogs);
		int logCount = tree.logs().size();
		if (tree.tooBig() || logCount < Math.max(TreesFallConfig.ABSOLUTE_MIN_LOGS, config.minLogs)) return true;
		if (config.requireNaturalLeaves && tree.leaves().isEmpty()) return true;

		// Durability: the tree only falls if the tool can pay for every log.
		boolean creative = player.isCreative();
		int cost = logCount * config.durabilityPerLog;
		if (!creative && config.checkDurability && tool.isDamageableItem() && cost > 0) {
			int remaining = tool.getMaxDamage() - tool.getDamageValue();
			int needed = config.protectTool ? cost + 1 : cost;
			if (remaining < needed) {
				if (config.notifyDurability) {
					player.sendOverlayMessage(Component.translatable(
							"message.treesfall.not_enough_durability", needed, logCount, remaining));
				}
				return true; // fall back to chopping just this one log
			}
		}

		fell(level, player, pos, state, tool, tree, creative, cost);
		return false;
	}

	private static void fell(ServerLevel level, Player player, BlockPos origin, BlockState originState,
			ItemStack tool, TreeScanner.Tree tree, boolean creative, int cost) {
		TreesFallConfig config = TreesFallConfig.get();
		ItemStack toolSnapshot = tool.copy(); // drops use the tool as it was (Fortune, Silk Touch)
		boolean doDrops = !creative && !player.preventsBlockDrops();

		List<BlockPos> positions = new ArrayList<>(tree.logs().size() + tree.leaves().size());
		List<BlockState> states = new ArrayList<>(positions.size());
		List<FallingTree.Drop> drops = new ArrayList<>();
		Map<BlockState, Integer> leafKinds = new HashMap<>();

		for (BlockPos pos : tree.logs()) {
			BlockState state = level.getBlockState(pos);
			positions.add(pos);
			states.add(state);
			if (doDrops) collectDrops(level, pos, state, player, toolSnapshot, drops);
			player.awardStat(Stats.BLOCK_MINED.get(state.getBlock()));
			player.causeFoodExhaustion(0.005f);
		}
		for (BlockPos pos : tree.leaves()) {
			BlockState state = level.getBlockState(pos);
			positions.add(pos);
			states.add(state);
			leafKinds.merge(state.getBlock().defaultBlockState(), 1, Integer::sum);
			if (doDrops && config.includeLeafDrops) collectDrops(level, pos, state, player, toolSnapshot, drops);
		}

		if (doDrops && config.guaranteeSapling && drops.stream().noneMatch(d -> d.stack().is(ItemTags.SAPLINGS))) {
			findSapling(level, origin, originState, leafKinds).ifPresent(s -> drops.add(new FallingTree.Drop(origin, s)));
		}

		// Remove the tree from the world. Leaves first, so removing logs doesn't schedule decay ticks.
		// Waterlogged blocks leave their water behind.
		level.levelEvent(player, LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, origin, Block.getId(originState));
		for (int i = positions.size() - 1; i >= 0; i--) {
			BlockPos pos = positions.get(i);
			level.setBlock(pos, states.get(i).getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
		}

		if (!creative && tool.isDamageableItem() && cost > 0) {
			tool.hurtAndBreak(cost, player, EquipmentSlot.MAINHAND);
		}

		int animated = config.animateLeaves ? config.maxAnimatedBlocks : Math.min(config.maxAnimatedBlocks, tree.logs().size());
		Vec3 fallDir = new Vec3(origin.getX() + 0.5 - player.getX(), 0, origin.getZ() + 0.5 - player.getZ());
		if (fallDir.lengthSqr() < 0.01) fallDir = player.getLookAngle();
		FALLING.add(new FallingTree(level, origin, fallDir, positions, states, tree.logs().size(), animated, drops));
	}

	private static void collectDrops(ServerLevel level, BlockPos pos, BlockState state, Player player,
			ItemStack tool, List<FallingTree.Drop> out) {
		for (ItemStack stack : Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, tool)) {
			if (!stack.isEmpty()) out.add(new FallingTree.Drop(pos, stack));
		}
	}

	/**
	 * A sapling for this tree. Re-rolls the tree's own leaf loot table (works for any tree, modded
	 * ones included), then falls back to guessing the sapling's name from the leaf or log name.
	 */
	private static Optional<ItemStack> findSapling(ServerLevel level, BlockPos pos, BlockState log,
			Map<BlockState, Integer> leafKinds) {
		BlockState leaf = leafKinds.entrySet().stream()
				.max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
		if (leaf != null) {
			for (int i = 0; i < SAPLING_ROLLS; i++) {
				for (ItemStack stack : Block.getDrops(leaf, level, pos, null, null, ItemStack.EMPTY)) {
					if (stack.is(ItemTags.SAPLINGS)) return Optional.of(stack.copyWithCount(1));
				}
			}
		}
		List<String> guesses = new ArrayList<>();
		if (leaf != null) {
			guesses.add(BuiltInRegistries.BLOCK.getKey(leaf.getBlock()).toString().replace("_leaves", "_sapling"));
		}
		String logId = BuiltInRegistries.BLOCK.getKey(log.getBlock()).toString().replace("stripped_", "");
		guesses.add(logId.replaceAll("_(log|wood|stem|hyphae)$", "_sapling"));
		for (String guess : guesses) {
			Identifier id = Identifier.tryParse(guess);
			if (id == null) continue;
			Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
			if (item.isPresent() && item.get().getDefaultInstance().is(ItemTags.SAPLINGS)) {
				return Optional.of(new ItemStack(item.get()));
			}
		}
		return Optional.empty();
	}
}
