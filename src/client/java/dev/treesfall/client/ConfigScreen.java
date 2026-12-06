package dev.treesfall.client;

import dev.treesfall.TreesFallConfig;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Cloth Config screen; only loaded when Cloth Config is installed. */
final class ConfigScreen {
	private static final TreesFallConfig DEFAULTS = new TreesFallConfig();

	private ConfigScreen() {}

	static Screen create(Screen parent) {
		TreesFallConfig c = TreesFallConfig.get();
		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable("config.treesfall.title"))
				.setSavingRunnable(TreesFallConfig::save);
		ConfigEntryBuilder e = builder.entryBuilder();

		ConfigCategory general = builder.getOrCreateCategory(Component.translatable("config.treesfall.category.general"));
		general.addEntry(e.startBooleanToggle(t("enabled"), c.enabled)
				.setDefaultValue(DEFAULTS.enabled).setSaveConsumer(v -> c.enabled = v).build());
		general.addEntry(e.startBooleanToggle(t("requireAxe"), c.requireAxe).setTooltip(tip("requireAxe"))
				.setDefaultValue(DEFAULTS.requireAxe).setSaveConsumer(v -> c.requireAxe = v).build());
		general.addEntry(e.startBooleanToggle(t("sneakToDisable"), c.sneakToDisable).setTooltip(tip("sneakToDisable"))
				.setDefaultValue(DEFAULTS.sneakToDisable).setSaveConsumer(v -> c.sneakToDisable = v).build());
		general.addEntry(e.startIntField(t("minLogs"), c.minLogs).setTooltip(tip("minLogs"))
				.setMin(TreesFallConfig.ABSOLUTE_MIN_LOGS).setMax(1024)
				.setDefaultValue(DEFAULTS.minLogs).setSaveConsumer(v -> c.minLogs = v).build());
		general.addEntry(e.startIntField(t("maxLogs"), c.maxLogs).setTooltip(tip("maxLogs"))
				.setMin(TreesFallConfig.ABSOLUTE_MIN_LOGS).setMax(4096)
				.setDefaultValue(DEFAULTS.maxLogs).setSaveConsumer(v -> c.maxLogs = v).build());
		general.addEntry(e.startBooleanToggle(t("requireNaturalLeaves"), c.requireNaturalLeaves).setTooltip(tip("requireNaturalLeaves"))
				.setDefaultValue(DEFAULTS.requireNaturalLeaves).setSaveConsumer(v -> c.requireNaturalLeaves = v).build());
		general.addEntry(e.startBooleanToggle(t("checkDurability"), c.checkDurability).setTooltip(tip("checkDurability"))
				.setDefaultValue(DEFAULTS.checkDurability).setSaveConsumer(v -> c.checkDurability = v).build());
		general.addEntry(e.startIntSlider(t("durabilityPerLog"), c.durabilityPerLog, 0, 10)
				.setDefaultValue(DEFAULTS.durabilityPerLog).setSaveConsumer(v -> c.durabilityPerLog = v).build());
		general.addEntry(e.startBooleanToggle(t("protectTool"), c.protectTool).setTooltip(tip("protectTool"))
				.setDefaultValue(DEFAULTS.protectTool).setSaveConsumer(v -> c.protectTool = v).build());
		general.addEntry(e.startBooleanToggle(t("notifyDurability"), c.notifyDurability)
				.setDefaultValue(DEFAULTS.notifyDurability).setSaveConsumer(v -> c.notifyDurability = v).build());

		ConfigCategory anim = builder.getOrCreateCategory(Component.translatable("config.treesfall.category.animation"));
		anim.addEntry(e.startIntSlider(t("fallDurationTicks"), c.fallDurationTicks, 10, 200).setTooltip(tip("fallDurationTicks"))
				.setDefaultValue(DEFAULTS.fallDurationTicks).setSaveConsumer(v -> c.fallDurationTicks = v).build());
		anim.addEntry(e.startBooleanToggle(t("animateLeaves"), c.animateLeaves).setTooltip(tip("animateLeaves"))
				.setDefaultValue(DEFAULTS.animateLeaves).setSaveConsumer(v -> c.animateLeaves = v).build());
		anim.addEntry(e.startIntField(t("maxAnimatedBlocks"), c.maxAnimatedBlocks).setTooltip(tip("maxAnimatedBlocks"))
				.setMin(1).setMax(4000)
				.setDefaultValue(DEFAULTS.maxAnimatedBlocks).setSaveConsumer(v -> c.maxAnimatedBlocks = v).build());
		anim.addEntry(e.startBooleanToggle(t("playSound"), c.playSound)
				.setDefaultValue(DEFAULTS.playSound).setSaveConsumer(v -> c.playSound = v).build());
		anim.addEntry(e.startIntSlider(t("soundVolume"), c.soundVolume, 0, 200)
				.setDefaultValue(DEFAULTS.soundVolume).setSaveConsumer(v -> c.soundVolume = v).build());
		anim.addEntry(e.startBooleanToggle(t("impactParticles"), c.impactParticles)
				.setDefaultValue(DEFAULTS.impactParticles).setSaveConsumer(v -> c.impactParticles = v).build());

		ConfigCategory drops = builder.getOrCreateCategory(Component.translatable("config.treesfall.category.drops"));
		drops.addEntry(e.startBooleanToggle(t("includeLeafDrops"), c.includeLeafDrops).setTooltip(tip("includeLeafDrops"))
				.setDefaultValue(DEFAULTS.includeLeafDrops).setSaveConsumer(v -> c.includeLeafDrops = v).build());
		drops.addEntry(e.startBooleanToggle(t("guaranteeSapling"), c.guaranteeSapling)
				.setDefaultValue(DEFAULTS.guaranteeSapling).setSaveConsumer(v -> c.guaranteeSapling = v).build());
		drops.addEntry(e.startBooleanToggle(t("dropAtLanding"), c.dropAtLanding).setTooltip(tip("dropAtLanding"))
				.setDefaultValue(DEFAULTS.dropAtLanding).setSaveConsumer(v -> c.dropAtLanding = v).build());

		return builder.build();
	}

	private static Component t(String key) {
		return Component.translatable("config.treesfall." + key);
	}

	private static Component tip(String key) {
		return Component.translatable("config.treesfall." + key + ".tooltip");
	}
}
