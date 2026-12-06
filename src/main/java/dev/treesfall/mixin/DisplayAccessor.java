package dev.treesfall.mixin;

import com.mojang.math.Transformation;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.class)
public interface DisplayAccessor {
	@Invoker("setTransformation")
	void treesfall$setTransformation(Transformation transformation);

	@Invoker("setTransformationInterpolationDuration")
	void treesfall$setInterpolationDuration(int ticks);

	/** Force-synced by vanilla, so calling it restarts the client-side interpolation. */
	@Invoker("setTransformationInterpolationDelay")
	void treesfall$setInterpolationDelay(int ticks);

	@Invoker("setViewRange")
	void treesfall$setViewRange(float range);
}
