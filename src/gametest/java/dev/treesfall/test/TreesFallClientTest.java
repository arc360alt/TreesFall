package dev.treesfall.test;

import dev.treesfall.client.ModMenuIntegration;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Real client + integrated server: chop a generated oak and screenshot the fall. */
public class TreesFallClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// The ModMenu "Configure" button opens this screen.
		context.setScreen(() -> new ModMenuIntegration().getModConfigScreenFactory().create(null));
		context.takeScreenshot("treesfall-config");
		context.setScreen(() -> null);

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksDownload();
			sp.getServer().runCommand("gamerule advance_time false");
			sp.getServer().runCommand("time set noon");
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("place feature minecraft:fancy_oak 0 -60 0");
			context.waitTicks(5);

			int base = sp.getServer().computeOnServer(server -> {
				var level = server.overworld();
				for (int y = -60; y < -50; y++) if (level.getBlockState(new BlockPos(0, y, 0)).is(BlockTags.LOGS)) return y;
				return Integer.MIN_VALUE;
			});
			if (base == Integer.MIN_VALUE) throw new AssertionError("no tree generated");

			// Chop the second log from the north side, so the tree falls south (+z).
			sp.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				player.teleportTo(0.5, base, -1.5);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
				player.gameMode.destroyBlock(new BlockPos(0, base + 1, 0));
			});
			// Watch from the side (east), looking west.
			sp.getServer().runCommand("tp @a 16 " + (base + 5) + " 5 90 15");
			context.takeScreenshot("treesfall-0-start");
			context.waitTicks(25);
			context.takeScreenshot("treesfall-1-tilting");
			context.waitTicks(15);
			context.takeScreenshot("treesfall-2-falling");
			context.waitTicks(20);
			context.takeScreenshot("treesfall-3-landed");
			int leftover = sp.getServer().computeOnServer(server -> {
				int n = 0;
				for (BlockPos p : BlockPos.betweenClosed(-8, base + 1, -8, 8, base + 20, 8)) {
					var st = server.overworld().getBlockState(p);
					if (st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES)) n++;
				}
				return n;
			});
			if (leftover > 0) throw new AssertionError(leftover + " tree blocks left behind");
		}
	}
}
