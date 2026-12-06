package dev.treesfall;

import com.mojang.math.Transformation;
import dev.treesfall.mixin.BlockDisplayAccessor;
import dev.treesfall.mixin.DisplayAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One tree in the middle of falling. Every block is a block display entity placed at the pivot
 * (the bottom of the chopped log); its transformation rotates it about that pivot, so the whole
 * tree swings down as one rigid body. When it lands the displays are removed and the drops spawn.
 */
public final class FallingTree {
	/** Display entities carry this tag so leftovers from a crash can be cleaned up on load. */
	public static final String ENTITY_TAG = "treesfall_falling";
	/** Ticks between transformation updates; the client interpolates smoothly in between. */
	private static final int STEP = 2;
	private static final float FINAL_ANGLE = (float) Math.toRadians(90);
	/** UUIDs of display entities owned by trees that are still falling. */
	private static final Set<UUID> LIVE_DISPLAYS = new HashSet<>();

	public static boolean isLive(UUID uuid) {
		return LIVE_DISPLAYS.contains(uuid);
	}

	private record Part(BlockState state, Vector3f offset, Display.BlockDisplay display) {}

	/** An item to spawn on landing, from the block at {@code source}. */
	public record Drop(BlockPos source, ItemStack stack) {}

	private final ServerLevel level;
	private final Vec3 pivot;
	private final BlockPos stump;
	private final Vector3f axis;
	private final int duration;
	private final int soundTick;
	private final List<Part> parts = new ArrayList<>();
	private final List<Drop> drops;
	private final List<Vector3f> logCenters = new ArrayList<>();
	private final List<BlockState> logStates = new ArrayList<>();
	private int age;
	private boolean finished;

	/**
	 * @param fallDir horizontal direction the tree falls toward (need not be normalised)
	 * @param blocks  every block to animate, as world position and state (logs first)
	 * @param logCount how many of {@code blocks} are logs, for impact particles
	 */
	public FallingTree(ServerLevel level, BlockPos stump, Vec3 fallDir, List<BlockPos> positions,
			List<BlockState> states, int logCount, int animateLimit, List<Drop> drops) {
		TreesFallConfig config = TreesFallConfig.get();
		this.level = level;
		this.stump = stump;
		this.duration = config.fallDurationTicks;
		this.soundTick = Math.max(0, duration - TreesFallConfig.SOUND_IMPACT_TICK);
		this.drops = drops;

		// Rotating "up" toward fallDir means rotating about up x fallDir = (dz, 0, -dx).
		Vector3f dir = new Vector3f((float) fallDir.x, 0, (float) fallDir.z);
		if (dir.lengthSquared() < 1.0e-6f) dir.set(1, 0, 0);
		dir.normalize();
		this.axis = new Vector3f(dir.z, 0, -dir.x);
		// Hinge on the bottom edge facing the fall, so the trunk comes to rest on the ground.
		this.pivot = new Vec3(stump.getX() + 0.5 + dir.x * 0.5, stump.getY(), stump.getZ() + 0.5 + dir.z * 0.5);

		for (int i = 0; i < positions.size(); i++) {
			BlockPos pos = positions.get(i);
			BlockState state = states.get(i);
			Vector3f offset = cornerOffset(pos);
			if (i < logCount) {
				logCenters.add(centerOffset(pos));
				logStates.add(state);
			}
			if (i < animateLimit) {
				parts.add(new Part(state, offset, spawnDisplay(state, offset)));
			}
		}
	}

	private Vector3f cornerOffset(BlockPos pos) {
		return new Vector3f((float) (pos.getX() - pivot.x), (float) (pos.getY() - pivot.y), (float) (pos.getZ() - pivot.z));
	}

	private Vector3f centerOffset(BlockPos pos) {
		return cornerOffset(pos).add(0.5f, 0.5f, 0.5f);
	}

	private Display.BlockDisplay spawnDisplay(BlockState state, Vector3f offset) {
		Display.BlockDisplay display = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
		if (display == null) return null;
		display.snapTo(pivot.x, pivot.y, pivot.z, 0, 0);
		display.addTag(ENTITY_TAG);
		((BlockDisplayAccessor) display).treesfall$setBlockState(state);
		DisplayAccessor accessor = (DisplayAccessor) display;
		accessor.treesfall$setTransformation(transformAt(offset, new Quaternionf()));
		accessor.treesfall$setViewRange(2.0f);
		LIVE_DISPLAYS.add(display.getUUID());
		level.addFreshEntity(display);
		return display;
	}

	private static Transformation transformAt(Vector3f offset, Quaternionf rotation) {
		// The model's vertex v ends up at rotation * (v + offset): rotate the block about the pivot.
		Vector3f translation = rotation.transform(new Vector3f(offset));
		return new Transformation(translation, new Quaternionf(rotation), new Vector3f(1, 1, 1), new Quaternionf());
	}

	private Quaternionf rotationAt(int tick) {
		float t = Math.clamp(tick / (float) duration, 0f, 1f);
		// Quadratic ease-in: slow creak at first, then accelerating like it's under gravity.
		return new Quaternionf().fromAxisAngleRad(axis, FINAL_ANGLE * t * t);
	}

	/** @return true once the tree has landed and can be forgotten. */
	public boolean tick() {
		if (finished) return true;
		TreesFallConfig config = TreesFallConfig.get();

		if (age == soundTick && config.playSound && config.soundVolume > 0) {
			level.playSound(null, pivot.x, pivot.y + 1, pivot.z, TreesFall.TREE_FALL_SOUND,
					SoundSource.BLOCKS, config.soundVolume / 100f, 0.95f + level.getRandom().nextFloat() * 0.1f);
		}

		if (age % STEP == 0 && age < duration) {
			int target = Math.min(age + STEP, duration);
			Quaternionf rotation = rotationAt(target);
			for (Part part : parts) {
				if (part.display() == null || part.display().isRemoved()) continue;
				DisplayAccessor accessor = (DisplayAccessor) part.display();
				accessor.treesfall$setTransformation(transformAt(part.offset(), rotation));
				accessor.treesfall$setInterpolationDuration(target - age);
				accessor.treesfall$setInterpolationDelay(0);
			}
		}

		age++;
		if (age > duration) {
			land();
			return true;
		}
		return false;
	}

	/** Ends the animation immediately: removes the displays and spawns the drops. */
	public void land() {
		if (finished) return;
		finished = true;
		TreesFallConfig config = TreesFallConfig.get();
		Quaternionf landed = rotationAt(duration);

		for (Part part : parts) {
			if (part.display() == null) continue;
			LIVE_DISPLAYS.remove(part.display().getUUID());
			part.display().discard();
		}

		if (config.impactParticles) {
			for (int i = 0; i < logCenters.size(); i++) {
				BlockPos at = landingPos(landed, logCenters.get(i));
				level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, at, Block.getId(logStates.get(i)));
			}
		}

		for (Drop drop : drops) {
			BlockPos at = config.dropAtLanding ? landingPos(landed, centerOffset(drop.source())) : stump;
			Block.popResource(level, at, drop.stack());
		}
	}

	/** Where a block ends up after the fall, nudged up out of any terrain it would sink into. */
	private BlockPos landingPos(Quaternionf rotation, Vector3f center) {
		Vector3f rotated = rotation.transform(new Vector3f(center));
		BlockPos pos = BlockPos.containing(pivot.x + rotated.x, pivot.y + rotated.y, pivot.z + rotated.z);
		if (!level.isLoaded(pos)) return stump;
		for (int i = 0; i < 8; i++) {
			if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return pos;
			pos = pos.above();
		}
		return stump;
	}
}
