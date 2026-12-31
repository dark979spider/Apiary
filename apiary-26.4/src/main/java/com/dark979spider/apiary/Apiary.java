package com.dark979spider.apiary;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Apiary implements ModInitializer {
	public static final String MOD_ID = "apiary";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	
	private static final Identifier AFTER_PROTECTION_PHASE = Identifier.fromNamespaceAndPath(MOD_ID, "after_protection");
	
	private ApiaryConfig config = new ApiaryConfig();
	
	private static final int FLOWER_SEARCH_RADIUS = 5;
	private static final int HIVE_SEARCH_RADIUS = 6;
	private static final int MAX_REPORTED_HIVES = 9;
	private static final int BASE_XP_REWARD = 2;
	private static final int BONUS_XP_PER_EXTRA = 1;
	
	private static final DustParticleOptions HONEYCOMB_DUST = new DustParticleOptions(0xEDBF33, 1.2f);
	private static final DustParticleOptions BEE_LOVE_DUST = new DustParticleOptions(0xFF6BBA, 1.0f);
	
	private static final ParticleOptions[] PARTICLE_EFFECTS = {
		ParticleTypes.WAX_ON,
		ParticleTypes.HAPPY_VILLAGER,
		ParticleTypes.END_ROD,
		ParticleTypes.ENCHANT,
		ParticleTypes.GLOW,
		ParticleTypes.SCRAPE,
		ParticleTypes.HEART,
		ParticleTypes.COMPOSTER,
		ParticleTypes.TOTEM_OF_UNDYING,
		ParticleTypes.CRIT,
		ParticleTypes.ENCHANTED_HIT,
		ParticleTypes.CHERRY_LEAVES,
		ParticleTypes.NOTE,
		ParticleTypes.FIREWORK,
		ParticleTypes.SOUL_FIRE_FLAME,
		ParticleTypes.WAX_OFF,
		ParticleTypes.PORTAL,
		ParticleTypes.NAUTILUS,
		ParticleTypes.FALLING_NECTAR,
		ParticleTypes.SNEEZE
	};
	
	private static final ParticleOptions[] FULL_MOON_PARTICLES = {
		ParticleTypes.END_ROD,
		ParticleTypes.ENCHANT,
		ParticleTypes.GLOW,
		ParticleTypes.TOTEM_OF_UNDYING,
		ParticleTypes.FIREWORK
	};
	
	private static final ParticleOptions[] SNOW_PARTICLES = {
		ParticleTypes.SNOWFLAKE,
		new ItemParticleOption(ParticleTypes.ITEM, Items.SNOWBALL),
		ParticleTypes.GLOW
	};

	@Override
	public void onInitialize() {
		config = ApiaryConfig.load();
		LOGGER.info("Apiary {} loaded", "5.3");
		
		UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, AFTER_PROTECTION_PHASE);
		UseBlockCallback.EVENT.register(AFTER_PROTECTION_PHASE, (player, level, hand, hitResult) -> {
			if (player.isSpectator()) {
				return InteractionResult.PASS;
			}
			
			ItemStack stack = player.getItemInHand(hand);
			BlockPos pos = hitResult.getBlockPos();
			BlockState state = level.getBlockState(pos);
			
			if (!stack.is(Items.SHEARS)) {
				return InteractionResult.PASS;
			}
			
			if (!(state.getBlock() instanceof BeehiveBlock)) {
				return InteractionResult.PASS;
			}
			
			int honeyLevel = state.getValue(BeehiveBlock.HONEY_LEVEL);
			
			if (player.isShiftKeyDown()) {
				if (!level.isClientSide()) {
					showHiveInfo((ServerLevel) level, player, pos, honeyLevel);
				}
				return InteractionResult.SUCCESS;
			}
			
			if (honeyLevel < 5) {
				return InteractionResult.PASS;
			}
			
			if (level.isClientSide()) {
				return InteractionResult.SUCCESS;
			}
			
			if (!(level.getBlockEntity(pos) instanceof BeehiveBlockEntity beehive)) {
				return InteractionResult.PASS;
			}
			
			ServerLevel serverLevel = (ServerLevel) level;
			RandomSource random = serverLevel.getRandom();
			
			boolean isNight = isNightTime(serverLevel);
			boolean isFullMoon = isNight && isFullMoonPhase(serverLevel, pos);
			Biome.Precipitation precip = getPrecipitationAt(serverLevel, pos);
			boolean isRainingAtHive = precip == Biome.Precipitation.RAIN;
			boolean isSnowingAtHive = precip == Biome.Precipitation.SNOW;
			boolean isThundering = serverLevel.isThundering() && (isRainingAtHive || isSnowingAtHive);
			boolean hasCampfire = hasCampfireBelow(level, pos);
			int flowersNearby = countFlowersNearby(level, pos);
			boolean hasFlowerBonus = flowersNearby >= config.flowersNeeded;
			boolean weatherCalm = config.weatherCalmsBees && (isRainingAtHive || isSnowingAtHive);
			
			int honeycombAmount = computeYield(isFullMoon, isNight, isRainingAtHive, isSnowingAtHive, hasFlowerBonus);
			
			int remaining = honeycombAmount;
			while (remaining > 0) {
				int count = Math.min(remaining, new ItemStack(Items.HONEYCOMB).getMaxStackSize());
				giveOrDrop(player, new ItemStack(Items.HONEYCOMB, count));
				remaining -= count;
			}
			
			boolean luckyDrop = random.nextDouble() * 100.0 < config.luckyHoneyBottleChance;
			if (luckyDrop) {
				giveOrDrop(player, new ItemStack(Items.HONEY_BOTTLE, 1));
			}
			
			int xpReward = BASE_XP_REWARD + (honeycombAmount - config.baseHoneycomb) * BONUS_XP_PER_EXTRA;
			if (config.giveXp && xpReward > 0) {
				ExperienceOrb.award(serverLevel, player.position(), xpReward);
			}
			
			if (hasFlowerBonus && config.regenerationFromFlowers) {
				player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, false, true));
			}
			
			swingHand(player, hand);
			
			float pitch = 0.9f + random.nextFloat() * 0.3f;
			level.playSound(null, pos, SoundEvents.BEEHIVE_SHEAR, SoundSource.BLOCKS, 1.0F, pitch);
			level.gameEvent(player, GameEvent.SHEAR, pos);
			player.awardStat(Stats.ITEM_USED.get(Items.SHEARS));
			
			if (honeycombAmount > config.baseHoneycomb) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.3F, 1.2F + random.nextFloat() * 0.3F);
			}
			
			if (luckyDrop) {
				level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.5F);
			}
			
			boolean beesCalm = hasCampfire || weatherCalm;
			if (beesCalm) {
				level.playSound(null, pos, SoundEvents.BEE_LOOP, SoundSource.NEUTRAL,
					0.4F, 0.9F + random.nextFloat() * 0.2F);
			}
			
			spawnHarvestParticles(serverLevel, random, pos, player, isFullMoon, isNight,
				isRainingAtHive, isSnowingAtHive, isThundering, hasCampfire, hasFlowerBonus, luckyDrop);
			
			if (!player.getAbilities().instabuild) {
				EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
				stack.hurtAndBreak(1, player, slot);
			}
			
			level.setBlockAndUpdate(pos, state.setValue(BeehiveBlock.HONEY_LEVEL, 0));
			
			if (!beesCalm) {
				if (!beehive.isEmpty()) {
					angerBeesOutsideHive(serverLevel, pos, player);
				}
				beehive.emptyAllLivingFromHive(player, state, BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
			}
			
			return InteractionResult.SUCCESS;
		});
	}
	
	private void spawnHarvestParticles(ServerLevel serverLevel, RandomSource random, BlockPos pos,
			Player player, boolean isFullMoon, boolean isNight,
			boolean isRainingAtHive, boolean isSnowingAtHive, boolean isThundering,
			boolean hasCampfire, boolean hasFlowerBonus, boolean luckyDrop) {
		ApiaryConfig.ParticleMode mode = config.particleMode();
		if (mode == ApiaryConfig.ParticleMode.OFF) {
			return;
		}
		
		Vec3 blockCenter = Vec3.atCenterOf(pos);
		Vec3 playerPos = new Vec3(player.getX(), player.getY() + 1.0, player.getZ());
		
		ParticleOptions trailParticle;
		int particleCount;
		int trailPoints;
		
		if (isFullMoon) {
			trailParticle = FULL_MOON_PARTICLES[random.nextInt(FULL_MOON_PARTICLES.length)];
			particleCount = 5;
			trailPoints = 30;
		} else if (isSnowingAtHive) {
			trailParticle = SNOW_PARTICLES[random.nextInt(SNOW_PARTICLES.length)];
			particleCount = 4;
			trailPoints = 24;
		} else if (isNight) {
			trailParticle = random.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.GLOW;
			particleCount = 3;
			trailPoints = 22;
		} else {
			trailParticle = PARTICLE_EFFECTS[random.nextInt(PARTICLE_EFFECTS.length)];
			particleCount = 2;
			trailPoints = 16;
		}
		
		int trailSteps = mode == ApiaryConfig.ParticleMode.FULL ? trailPoints : 0;
		double spiralRadius = 0.5;
		for (int i = 0; i < trailSteps; i++) {
			double progress = i / (double) trailPoints;
			Vec3 linePos = blockCenter.lerp(playerPos, progress);
			
			double angle = progress * Math.PI * 4;
			double shrink = 1.0 - progress * 0.7;
			double spiralX = Math.cos(angle) * spiralRadius * shrink;
			double spiralZ = Math.sin(angle) * spiralRadius * shrink;
			double spiralX2 = Math.cos(angle + Math.PI) * spiralRadius * shrink;
			double spiralZ2 = Math.sin(angle + Math.PI) * spiralRadius * shrink;
			
			double jitterX = (random.nextDouble() - 0.5) * 0.15;
			double jitterY = (random.nextDouble() - 0.5) * 0.15;
			double jitterZ = (random.nextDouble() - 0.5) * 0.15;
			
			serverLevel.sendParticles(
				trailParticle,
				linePos.x + spiralX + jitterX,
				linePos.y + jitterY,
				linePos.z + spiralZ + jitterZ,
				particleCount, 0.0, 0.0, 0.0, 0.0
			);
			serverLevel.sendParticles(
				HONEYCOMB_DUST,
				linePos.x + spiralX2,
				linePos.y,
				linePos.z + spiralZ2,
				1, 0.0, 0.0, 0.0, 0.0
			);
		}
		
		serverLevel.sendParticles(
			ParticleTypes.WAX_ON,
			blockCenter.x, blockCenter.y, blockCenter.z,
			14, 0.4, 0.4, 0.4, 0.0
		);
		serverLevel.sendParticles(
			HONEYCOMB_DUST,
			blockCenter.x, blockCenter.y, blockCenter.z,
			8, 0.3, 0.3, 0.3, 0.0
		);
		
		serverLevel.sendParticles(
			ParticleTypes.WAX_ON,
			playerPos.x, playerPos.y, playerPos.z,
			6, 0.2, 0.2, 0.2, 0.0
		);
		serverLevel.sendParticles(
			HONEYCOMB_DUST,
			playerPos.x, playerPos.y + 0.3, playerPos.z,
			4, 0.15, 0.15, 0.15, 0.0
		);
		
		if (isFullMoon) {
			serverLevel.sendParticles(
				ParticleTypes.TOTEM_OF_UNDYING,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				25, 0.6, 0.6, 0.6, 0.15
			);
			serverLevel.sendParticles(
				ParticleTypes.END_ROD,
				playerPos.x, playerPos.y, playerPos.z,
				18, 0.4, 0.6, 0.4, 0.03
			);
			for (int i = 0; i < 12; i++) {
				double angle = (i / 12.0) * Math.PI * 2;
				serverLevel.sendParticles(
					HONEYCOMB_DUST,
					blockCenter.x + Math.cos(angle) * 0.8,
					blockCenter.y + 0.5,
					blockCenter.z + Math.sin(angle) * 0.8,
					2, 0.0, 0.0, 0.0, 0.0
				);
			}
		}
		
		if (isSnowingAtHive) {
			serverLevel.sendParticles(
				ParticleTypes.SNOWFLAKE,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				15, 0.5, 0.3, 0.5, 0.02
			);
		}
		
		if (isRainingAtHive) {
			serverLevel.sendParticles(
				ParticleTypes.SPLASH,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				12, 0.3, 0.1, 0.3, 0.0
			);
			serverLevel.sendParticles(
				ParticleTypes.RAIN,
				blockCenter.x, blockCenter.y + 1.0, blockCenter.z,
				10, 0.5, 0.2, 0.5, 0.0
			);
		}
		
		if (isThundering) {
			serverLevel.sendParticles(
				ParticleTypes.ELECTRIC_SPARK,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				8, 0.3, 0.3, 0.3, 0.08
			);
		}
		
		if (isNight && !isFullMoon) {
			serverLevel.sendParticles(
				ParticleTypes.GLOW,
				blockCenter.x, blockCenter.y, blockCenter.z,
				10, 0.4, 0.4, 0.4, 0.0
			);
		}
		
		if (hasCampfire && !isRainingAtHive) {
			for (int i = 0; i < 8; i++) {
				double angle = (i / 8.0) * Math.PI * 2;
				serverLevel.sendParticles(
					ParticleTypes.CAMPFIRE_COSY_SMOKE,
					blockCenter.x + Math.cos(angle) * 0.6,
					blockCenter.y - 0.3,
					blockCenter.z + Math.sin(angle) * 0.6,
					1, 0.0, 0.05, 0.0, 0.0
				);
			}
		}
		
		if (hasFlowerBonus) {
			serverLevel.sendParticles(
				ParticleTypes.HEART,
				blockCenter.x, blockCenter.y + 1.0, blockCenter.z,
				5, 0.4, 0.3, 0.4, 0.0
			);
			serverLevel.sendParticles(
				BEE_LOVE_DUST,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				12, 0.5, 0.4, 0.5, 0.0
			);
			serverLevel.sendParticles(
				ParticleTypes.HAPPY_VILLAGER,
				blockCenter.x, blockCenter.y + 0.3, blockCenter.z,
				8, 0.4, 0.3, 0.4, 0.0
			);
		}
		
		if (luckyDrop) {
			serverLevel.sendParticles(
				ParticleTypes.FIREWORK,
				playerPos.x, playerPos.y + 0.5, playerPos.z,
				40, 0.6, 0.6, 0.6, 0.2
			);
			serverLevel.sendParticles(
				ParticleTypes.TOTEM_OF_UNDYING,
				playerPos.x, playerPos.y, playerPos.z,
				30, 0.5, 0.8, 0.5, 0.15
			);
			serverLevel.sendParticles(
				HONEYCOMB_DUST,
				blockCenter.x, blockCenter.y + 0.5, blockCenter.z,
				25, 0.6, 0.6, 0.6, 0.1
			);
		}
	}
	
	private void giveOrDrop(Player player, ItemStack stack) {
		player.getInventory().add(stack);
		if (!stack.isEmpty()) {
			player.drop(stack, false, Prediction.SERVER_ONLY);
		}
	}
	
	private void swingHand(Player player, InteractionHand hand) {
		player.swing(hand, SwingAnimation.DEFAULT, false);
	}
	
	private void angerBeesOutsideHive(ServerLevel level, BlockPos pos, Player player) {
		AABB area = new AABB(pos).inflate(8.0, 6.0, 8.0);
		for (Entity entity : level.getEntities((Entity) null, area,
				e -> "minecraft:bee".equals(EntityType.getKey(e.getType()).toString()))) {
			if (entity instanceof Mob bee && bee.getTarget() == null) {
				bee.setTarget(player);
			}
		}
	}
	
	private void showHiveInfo(ServerLevel level, Player player, BlockPos pos, int honeyLevel) {
		boolean isNight = isNightTime(level);
		boolean isFullMoon = isNight && isFullMoonPhase(level, pos);
		Biome.Precipitation precip = getPrecipitationAt(level, pos);
		boolean isRaining = precip == Biome.Precipitation.RAIN;
		boolean isSnowing = precip == Biome.Precipitation.SNOW;
		boolean hasCampfire = hasCampfireBelow(level, pos);
		int flowerCount = countFlowersNearby(level, pos);
		boolean hasFlowers = flowerCount >= config.flowersNeeded;
		int readyHives = countReadyHivesNearby(level, pos);
		
		int predicted = computeYield(isFullMoon, isNight, isRaining, isSnowing, hasFlowers);
		
		StringBuilder info = new StringBuilder();
		info.append("Honey: ").append(honeyLevel).append("/5");
		
		if (honeyLevel >= 5) {
			info.append(" | Yield: ").append(predicted);
		} else {
			info.append(" (not ready)");
		}
		
		info.append(" | Flowers: ").append(Math.min(flowerCount, config.flowersNeeded))
			.append("/").append(config.flowersNeeded);
		
		StringBuilder bonuses = new StringBuilder();
		if (isFullMoon) bonuses.append("Full Moon ");
		else if (isNight) bonuses.append("Night ");
		if (isRaining) bonuses.append("Rain ");
		if (isSnowing) bonuses.append("Snow ");
		if (hasFlowers) bonuses.append("Flowers ");
		
		if (bonuses.length() > 0) {
			info.append(" | ").append(bonuses.toString().trim());
		}
		
		boolean hiveEmpty = true;
		if (level.getBlockEntity(pos) instanceof BeehiveBlockEntity hive) {
			hiveEmpty = hive.isEmpty();
			info.append(" | Bees inside: ").append(hive.getOccupantCount())
				.append("/").append(BeehiveBlockEntity.MAX_OCCUPANTS);
		}
		
		if (hasCampfire || (config.weatherCalmsBees && (isRaining || isSnowing))) {
			info.append(" | Bees calm");
		} else if (hiveEmpty) {
			info.append(" | No bees home");
		} else {
			info.append(" | Bees will attack");
		}
		
		if (readyHives > 0) {
			info.append(" | ").append(readyHives)
				.append(readyHives >= MAX_REPORTED_HIVES ? "+" : "")
				.append(" more ready nearby");
		}
		
		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendSystemMessage(Component.literal(info.toString()), true);
		}
	}
	
	private int computeYield(boolean isFullMoon, boolean isNight, boolean isRaining, boolean isSnowing, boolean hasFlowers) {
		int amount = config.baseHoneycomb;
		if (isFullMoon) {
			amount = Math.max(config.baseHoneycomb * config.fullMoonMultiplier,
				config.baseHoneycomb + config.nightBonus);
		} else if (isNight) {
			amount += config.nightBonus;
		}
		if (isRaining) amount += config.rainBonus;
		if (isSnowing) amount += config.snowBonus;
		if (hasFlowers) amount += config.flowerBonus;
		return amount;
	}
	
	private Biome.Precipitation getPrecipitationAt(ServerLevel level, BlockPos pos) {
		return level.precipitationAt(pos.above());
	}
	
	private int countReadyHivesNearby(Level level, BlockPos origin) {
		int count = 0;
		int r = HIVE_SEARCH_RADIUS;
		BlockPos.MutableBlockPos checkPos = new BlockPos.MutableBlockPos();
		
		for (int x = -r; x <= r; x++) {
			for (int y = -r; y <= r; y++) {
				for (int z = -r; z <= r; z++) {
					checkPos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
					if (checkPos.equals(origin) || !level.isLoaded(checkPos)) {
						continue;
					}
					BlockState s = level.getBlockState(checkPos);
					if (s.getBlock() instanceof BeehiveBlock && s.getValue(BeehiveBlock.HONEY_LEVEL) >= 5) {
						count++;
						if (count >= MAX_REPORTED_HIVES) {
							return count;
						}
					}
				}
			}
		}
		return count;
	}
	
	private int countFlowersNearby(Level level, BlockPos pos) {
		int count = 0;
		int r = FLOWER_SEARCH_RADIUS;
		BlockPos.MutableBlockPos checkPos = new BlockPos.MutableBlockPos();
		
		for (int x = -r; x <= r; x++) {
			for (int y = -2; y <= 2; y++) {
				for (int z = -r; z <= r; z++) {
					checkPos.set(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
					if (!level.isLoaded(checkPos)) {
						continue;
					}
					BlockState flower = level.getBlockState(checkPos);
					if (flower.is(BlockTags.BEE_ATTRACTIVE) && !isUpperHalf(flower)) {
						count++;
						if (count >= config.flowersNeeded) return count;
					}
				}
			}
		}
		return count;
	}
	
	private boolean isUpperHalf(BlockState state) {
		return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
			&& state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
	}
	
	private boolean isFullMoonPhase(ServerLevel level, BlockPos pos) {
		return level.getMoonBrightness(pos) >= 0.99F;
	}
	
	private boolean isNightTime(ServerLevel level) {
		if (!level.dimensionType().hasSkyLight()) {
			return false;
		}
		long timeOfDay = level.getDefaultClockTime() % 24000;
		return timeOfDay >= 13000 && timeOfDay < 23000;
	}
	
	private boolean hasCampfireBelow(Level level, BlockPos pos) {
		return CampfireBlock.isSmokeyPos(level, pos);
	}
}
