package dev.treesfall;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings stored in config/treesfall.json. Edited in-game through ModMenu + Cloth Config. */
public final class TreesFallConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("treesfall.json");
	public static final int ABSOLUTE_MIN_LOGS = 3;
	/** Tick at which the crash in tree_fall.ogg is heard. */
	public static final int SOUND_IMPACT_TICK = 50;

	private static TreesFallConfig instance = new TreesFallConfig();

	// General
	public boolean enabled = true;
	public boolean requireAxe = true;
	public boolean sneakToDisable = true;
	public int minLogs = 3;
	public int maxLogs = 256;
	public boolean requireNaturalLeaves = true;
	public boolean checkDurability = true;
	public int durabilityPerLog = 1;
	public boolean protectTool = true;
	public boolean notifyDurability = true;

	// Animation & sound
	public int fallDurationTicks = 50;
	public boolean animateLeaves = true;
	public int maxAnimatedBlocks = 600;
	public boolean playSound = true;
	public int soundVolume = 100;
	public boolean impactParticles = true;

	// Drops
	public boolean includeLeafDrops = true;
	public boolean guaranteeSapling = true;
	public boolean dropAtLanding = true;

	public static TreesFallConfig get() {
		return instance;
	}

	public static void load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				TreesFallConfig loaded = GSON.fromJson(reader, TreesFallConfig.class);
				if (loaded != null) instance = loaded;
			} catch (Exception e) {
				TreesFall.LOGGER.error("Could not read {}, using defaults", FILE, e);
			}
		}
		instance.clamp();
		save();
	}

	public static void save() {
		instance.clamp();
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			TreesFall.LOGGER.error("Could not save {}", FILE, e);
		}
	}

	private void clamp() {
		minLogs = Math.max(ABSOLUTE_MIN_LOGS, minLogs);
		maxLogs = Math.max(minLogs, maxLogs);
		durabilityPerLog = Math.max(0, durabilityPerLog);
		fallDurationTicks = Math.clamp(fallDurationTicks, 10, 200);
		maxAnimatedBlocks = Math.clamp(maxAnimatedBlocks, 1, 4000);
		soundVolume = Math.clamp(soundVolume, 0, 400);
	}
}
