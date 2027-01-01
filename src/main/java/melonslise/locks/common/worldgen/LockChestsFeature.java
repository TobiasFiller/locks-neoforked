package melonslise.locks.common.worldgen;

import com.mojang.serialization.Codec;

import melonslise.locks.common.util.Lockable;
import melonslise.locks.common.util.LocksUtil;
import melonslise.locks.common.util.LocksWorldAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public class LockChestsFeature extends Feature<NoneFeatureConfiguration>
{
	public LockChestsFeature(Codec<NoneFeatureConfiguration> codec)
	{
		super(codec);
	}

	@Override
	public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context)
	{
		WorldGenLevel world = context.level();
		RandomSource rng = context.random();
		BlockPos pos = context.origin();

		// Resolve the biome from the generation context's chunk cache, never via level.getBiome(pos):
		// this place() runs on a worldgen worker and a blocking chunk fetch would deadlock the server.
		Holder<Biome> biome = LocksWorldAccess.biomeAt(world, pos);
		Lockable lkb = LocksUtil.createChestLockable(world, world.getLevel(), pos, rng, biome);
		if (lkb == null)
			return false;

		// Store it without loading anything. During chunk generation the chunks it touches are still
		// ProtoChunks, so this queues the lockable in their pending lists rather than going through
		// LockableHandler#add, which only sees chunks that are already fully loaded and would silently
		// refuse it. See ChunkLockWriter for the three chunk states it handles.
		ChunkLockWriter.write(lkb, world, world.getLevel());
		return true;
	}
}
