package melonslise.locks.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import javax.annotation.Nullable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import melonslise.locks.Locks;
import melonslise.locks.common.capability.ILockableHandler;
import melonslise.locks.common.config.LocksConfig;
import melonslise.locks.common.init.LocksCapabilities;
import melonslise.locks.common.util.Cuboid6i;
import melonslise.locks.common.util.Lock;
import melonslise.locks.common.util.Lockable;
import melonslise.locks.common.util.LockableInfo;
import melonslise.locks.common.util.LocksUtil;
import melonslise.locks.common.util.LocksWorldAccess;
import melonslise.locks.common.util.Transform;
import melonslise.locks.common.worldgen.ChunkLockWriter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

@Mixin(StructureTemplate.class)
public class StructureTemplateMixin
{
	private final List<LockableInfo> lockableInfos = new ArrayList<>();

	@Inject(at = @At("HEAD"), method = "fillFromWorld", remap = false)
	private void fillFromWorld(Level world, BlockPos start, Vec3i size, boolean takeEntities, @Nullable Block toIgnore, CallbackInfo ci)
	{
		if (size.getX() >= 1 && size.getY() >= 1 && size.getZ() >= 1)
		{
			this.lockableInfos.clear();
			ILockableHandler handler = LocksCapabilities.getHandler(world);
			if(handler == null)
				return;
			Cuboid6i bb = new Cuboid6i(start, start.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1));
			// fillFromWorld can run on a C2ME worker thread. Use the handler's synchronized snapshot rather than
			// copying getLoaded() directly: building a copy of the fastutil map while the main thread rehashes it
			// reads a torn backing array -> ArrayIndexOutOfBoundsException ("Index -1"). snapshotLoaded() takes
			// the handler's monitor so the read is consistent with concurrent main-thread mutations.
			for(Lockable lkb : handler.snapshotLoaded())
			{
				if(!lkb.bb.intersects(bb))
					continue;
				Cuboid6i newBB = bb.intersection(lkb.bb).offset(-start.getX(), -start.getY(), -start.getZ());
				this.lockableInfos.add(new LockableInfo(newBB, lkb.lock.copy(), lkb.tr, lkb.stack.copy(), lkb.id));
			}
		}
	}

	// Second return: the one that reports a successful placement. (The first is the early "no palette" return,
	// the third the failure return.)
	//
	// This runs on a chunk-generation worker while the chunks involved are still ProtoChunks, so the lockables
	// must NOT go through LockableHandler#add here: it was previously deferred to the next server tick, but the
	// chunk is still being generated then (its promotion to a LevelChunk is queued behind the lighting step),
	// so getChunkNow returned null and every lock was silently dropped. That is why locks captured in a structure
	// template appeared when the template was loaded by hand into loaded terrain, but never when the structure
	// generated naturally. ChunkLockWriter stores them the same way world-generated chest locks are stored.
	@Inject(at = @At(value = "RETURN", ordinal = 1), method = "placeInWorld", remap = false)
	private void placeInWorld(ServerLevelAccessor world, BlockPos start, BlockPos size, StructurePlaceSettings settings, RandomSource rng, int i, CallbackInfoReturnable<Boolean> cir)
	{
		ServerLevel level;
		try
		{
			level = world.getLevel();
		}
		catch(Exception e)
		{
			Locks.LOGGER.warn(world + "#getLevel threw an error! Skipping lockable placement for this template ");
			return;
		}
		// The lockable constructor allocates its id from the level's handler, so a level without one (the client)
		// cannot place template locks.
		if(LocksCapabilities.getHandler(level) == null)
			return;
		// During chunk generation a template is placed once per chunk it intersects, each call limited to that
		// chunk's writable area (TemplateStructurePiece#postProcess sets the placement bounding box); a null box
		// means the whole template is placed at once (structure block, /place). Lockables outside the box are
		// left to the call for the chunk they are in.
		BoundingBox box = settings.getBoundingBox();
		for(LockableInfo lkb : this.lockableInfos)
		{
			BlockPos pos1 = LocksUtil.transform(lkb.bb.x1, lkb.bb.y1, lkb.bb.z1, settings);
			BlockPos pos2 = LocksUtil.transform(lkb.bb.x2, lkb.bb.y2, lkb.bb.z2, settings);
			Cuboid6i bb = new Cuboid6i(pos1.getX() + start.getX(), pos1.getY() + start.getY(), pos1.getZ() + start.getZ(), pos2.getX() + start.getX(), pos2.getY() + start.getY(), pos2.getZ() + start.getZ());
			// Randomized template locks obey the same biome gate as worldgen. Evaluate it at the lockable's own
			// position, not the structure origin (a structure can span several biomes), and read it without
			// loading: placeInWorld runs on a chunk-generation worker in 1.21.1, where Level#getBiome joins a
			// chunk future and deadlocks the server. An unavailable biome fails safe (no gated lock).
			BlockPos center = new BlockPos(bb.x1 + (bb.x2 - bb.x1) / 2, bb.y1 + (bb.y2 - bb.y1) / 2, bb.z1 + (bb.z2 - bb.z1) / 2);
			boolean gatedAllowed = LocksUtil.biomeGatedLocksAllowed(LocksWorldAccess.biomeAt(world, center));
			ItemStack stack = LocksConfig.RANDOMIZE_LOADED_LOCKS.get() ? LocksConfig.getRandomLock(rng, gatedAllowed) : lkb.stack;
			// Every generated lock can be gated out here (e.g. a netherite-only template dropped in the Overworld,
			// or an empty draw). Keep the template's own lock in that case rather than minting a lockless Lockable.
			boolean randomized = LocksConfig.RANDOMIZE_LOADED_LOCKS.get() && !stack.isEmpty();
			if(!randomized)
				stack = lkb.stack;
			// A template whose lock stack did not survive being saved and loaded has nothing to put on the chest.
			// Storing it anyway would leave an invisible lockable that blocks the chest until the chunk reloads
			// and drops it ("empty lock stack").
			if(stack.isEmpty())
			{
				LockableInfo.warnEmptyStack(bb);
				continue;
			}
			if(box != null && !box.intersects(bb.toBoundingBox()))
				continue;
			// Never hand out the template's own Lock: reusing it would give every placement of this structure —
			// and the world lock the template was captured from — one shared object and one shared combination.
			// With randomization off the credential is preserved (existing keys keep working), but the pin order
			// is drawn fresh for each placement.
			Lock lock = randomized
				? Lock.from(stack)
				: Lock.generate(lkb.lock.id, lkb.lock.getLength(), lkb.lock.isLocked(), ThreadLocalRandom.current());
			Transform tr = Transform.fromDirectionAndFace(settings.getRotation().rotate(settings.getMirror().getRotation(lkb.tr.dir).rotate(lkb.tr.dir)), lkb.tr.face, Direction.NORTH);
			// The lockable is created only if no lockable with this bounding box has been stored yet, because the
			// call for a neighbouring chunk offers a border-spanning lockable a second time.
			ItemStack lockStack = stack;
			ChunkLockWriter.writeOnce(bb, () -> new Lockable(bb, lock, tr, lockStack, level), world, level);
		}
	}

	private static final String KEY_LOCKABLES = "Lockables";

	@Inject(at = @At("HEAD"), method = "save", remap = false)
	private void save(CompoundTag nbt, CallbackInfoReturnable<CompoundTag> cir)
	{
		ListTag list = new ListTag();
		for(LockableInfo lkb : this.lockableInfos)
			list.add(LockableInfo.toNbt(lkb));
		nbt.put(KEY_LOCKABLES, list);
	}

	@Inject(at = @At("HEAD"), method = "load", remap = false)
	private void read(HolderGetter<Block> blockGetter, CompoundTag nbt, CallbackInfo ci)
	{
		this.lockableInfos.clear();
		ListTag list = nbt.getList(KEY_LOCKABLES, Tag.TAG_COMPOUND);
		for(int a = 0, b = list.size(); a < b; ++a)
			this.lockableInfos.add(LockableInfo.fromNbt(list.getCompound(a)));
	}
}
