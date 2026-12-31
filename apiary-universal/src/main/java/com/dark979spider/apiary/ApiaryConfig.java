package com.dark979spider.apiary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

public final class ApiaryConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	
	public int baseHoneycomb = 3;
	public int nightBonus = 1;
	public int fullMoonMultiplier = 2;
	public int rainBonus = 1;
	public int snowBonus = 1;
	public int flowerBonus = 1;
	public int flowersNeeded = 3;
	
	public double luckyHoneyBottleChance = 1.0;
	
	public boolean giveXp = true;
	public boolean regenerationFromFlowers = true;
	public boolean weatherCalmsBees = true;
	
	public String particles = "full";
	
	public enum ParticleMode { FULL, REDUCED, OFF }
	
	public ParticleMode particleMode() {
		return switch (particles == null ? "" : particles.trim().toLowerCase()) {
			case "reduced" -> ParticleMode.REDUCED;
			case "off" -> ParticleMode.OFF;
			default -> ParticleMode.FULL;
		};
	}
	
	public static ApiaryConfig load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve("apiary.json");
		ApiaryConfig config = new ApiaryConfig();
		
		if (!Files.exists(path)) {
			write(path, config);
			return config;
		}
		
		String text;
		JsonElement root;
		try {
			text = Files.readString(path, StandardCharsets.UTF_8);
			root = JsonParser.parseString(text);
		} catch (IOException | JsonParseException e) {
			Apiary.LOGGER.warn("Could not read {}, using default settings: {}", path, e.getMessage());
			return config;
		}
		
		if (root.isJsonNull()) {
			write(path, config);
			return config;
		}
		if (!root.isJsonObject()) {
			Apiary.LOGGER.warn("{} must be a JSON object, using default settings", path);
			return config;
		}
		
		JsonObject json = root.getAsJsonObject();
		Set<String> known = knownKeys();
		boolean hasUnknown = false;
		for (String key : json.keySet()) {
			if (!known.contains(key)) {
				hasUnknown = true;
				String suggestion = known.stream().filter(k -> k.equalsIgnoreCase(key)).findFirst()
					.map(k -> " (did you mean '" + k + "'?)").orElse("");
				Apiary.LOGGER.warn("Unknown option '{}' in {} is ignored{}", key, path, suggestion);
			}
		}
		boolean missingOptions = known.stream().anyMatch(k -> !json.has(k));
		
		try {
			ApiaryConfig read = GSON.fromJson(json, ApiaryConfig.class);
			if (read != null) {
				config = read;
			}
		} catch (JsonParseException e) {
			Apiary.LOGGER.warn("Could not read {}, using default settings: {}", path, e.getMessage());
			return new ApiaryConfig();
		}
		config.clamp();
		
		if (missingOptions) {
			if (hasUnknown || text.contains("//") || text.contains("/*")) {
				Apiary.LOGGER.info("{} is missing some options; their defaults are used. "
					+ "The file wasn't updated so your edits are kept.", path);
			} else {
				write(path, config);
			}
		}
		return config;
	}
	
	private static Set<String> knownKeys() {
		Set<String> keys = new LinkedHashSet<>();
		for (Field field : ApiaryConfig.class.getFields()) {
			if (!Modifier.isStatic(field.getModifiers())) {
				keys.add(field.getName());
			}
		}
		return keys;
	}
	
	private static void write(Path path, ApiaryConfig config) {
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException e) {
			Apiary.LOGGER.warn("Could not write {}: {}", path, e.getMessage());
		}
	}
	
	private void clamp() {
		baseHoneycomb = clamp("baseHoneycomb", baseHoneycomb, 0, 64);
		nightBonus = clamp("nightBonus", nightBonus, 0, 64);
		fullMoonMultiplier = clamp("fullMoonMultiplier", fullMoonMultiplier, 1, 8);
		rainBonus = clamp("rainBonus", rainBonus, 0, 64);
		snowBonus = clamp("snowBonus", snowBonus, 0, 64);
		flowerBonus = clamp("flowerBonus", flowerBonus, 0, 64);
		flowersNeeded = clamp("flowersNeeded", flowersNeeded, 1, 50);
		if (Double.isNaN(luckyHoneyBottleChance)) {
			luckyHoneyBottleChance = 1.0;
		}
		double chance = Math.max(0.0, Math.min(100.0, luckyHoneyBottleChance));
		if (chance != luckyHoneyBottleChance) {
			Apiary.LOGGER.warn("luckyHoneyBottleChance {} is out of range (0-100), using {}", luckyHoneyBottleChance, chance);
			luckyHoneyBottleChance = chance;
		}
		if (particleMode() == ParticleMode.FULL && !"full".equalsIgnoreCase(String.valueOf(particles).trim())) {
			Apiary.LOGGER.warn("Unknown particles setting '{}', using 'full'", particles);
		}
		particles = particleMode().name().toLowerCase();
	}
	
	private static int clamp(String name, int value, int min, int max) {
		int clamped = Math.max(min, Math.min(max, value));
		if (clamped != value) {
			Apiary.LOGGER.warn("{} {} is out of range ({}-{}), using {}", name, value, min, max, clamped);
		}
		return clamped;
	}
}
