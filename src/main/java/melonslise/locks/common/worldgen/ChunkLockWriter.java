package melonslise.locks.common.worldgen;

import java.util.List;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import melonslise.locks.common.capability.ILockableHandler;
import melonslise.locks.common.capability.ILockableStorage;
import melonslise.locks.common.init.LocksCapabilities;
import melonslise.locks.common.util.Cuboid6i;
import melonslise.locks.common.util.ILockableProvider;
import melonslise.locks.common.util.Lockable;
import melonslise.locks.common.util.LocksThreadUtil;
import melonslise.locks.common.util.LocksWorldAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Stores a generated lockable in the chunks it occupies, without ever loading a chunk.
 *
 * <p>A lockable lives in the {@link ILockableStorage} of every chunk its bounding box touches, and that storage
 * only exists once a chunk is a {@link LevelChunk}. That is a problem for everything generated during chunk
 * generation, because structure placement and features run while the chunk is still a {@code ProtoChunk} and
 * {@code LockableHandler#add} only sees fully loaded chunks ({@code getChunkNow} returns {@code null}
 * otherwise) — it would silently refuse the lockable. This writer does the job for all three states a chunk
 * can be in when a lockable is generated:
 * <ul>
 * <li>a {@code ProtoChunk} still being generated: the lockable is queued in its pending list, which
 * {@code LevelChunkMixin} drains into the chunk's storage when the chunk is promoted to a {@code LevelChunk};</li>
 * <li>an {@link ImposterProtoChunk}, i.e. an already finished chunk re-entering a generation region: the
 * lockable goes straight into the wrapped chunk's storage, because that chunk's drain has already run;</li>
 * <li>a live {@code LevelChunk} (a structure placed into loaded terrain, for example): the regular
 * {@link ILockableHandler#add} path, on the server thread.</li>
 * </ul>
 *
 * <p>Every chunk is obtained through {@link LocksWorldAccess#chunkIfPresent}; one that cannot be read without
 * loading is skipped rather than force-loaded, because a blocking fetch from a worldgen worker deadlocks the
 * server.
 */
public final class ChunkLockWriter
{
	private ChunkLockWriter()
	{}

	// Makes "is this lockable already stored here?" and "store it" one atomic step across every chunk the
	// lockable touches. A structure template is placed once per chunk it intersects, so the same lockable can be
	// offered by several calls at once on parallel worldgen workers (C2ME); without this, two of them could both
	// decide to create it and the chest would end up with two overlapping locks.
	private static final Object WRITE_LOCK = new Object();

	/**
	 * Stores {@code lkb} in every readable chunk it occupies.
	 *
	 * @param lkb    a lockable that has not been stored anywhere yet
	 * @param access the level the lockable was created for: the {@code WorldGenRegion} during chunk generation,
	 *               the {@code ServerLevel} itself otherwise
	 * @param level  the owning level, supplying the lockable handler and the server thread
	 * @return whether the lockable was stored in at least one chunk, or — for chunks that are already fully
	 *         loaded — handed over to the lockable handler for at least one of them
	 */
	public static boolean write(Lockable lkb, LevelAccessor access, ServerLevel level)
	{
		synchronized(WRITE_LOCK)
		{
			return writeIntoChunks(lkb, access, level);
		}
	}

	/**
	 * Stores one lockable for {@code bb}, at most once. If a lockable with exactly that bounding box is already
	 * stored in a chunk the box touches, it is reused instead of creating a second, overlapping one; otherwise
	 * {@code factory} builds it. This is what lets a caller that is invoked once per chunk simply offer all of
	 * its lockables every time.
	 *
	 * @return the same as {@link #write}
	 */
	public static boolean writeOnce(Cuboid6i bb, Supplier<Lockable> factory, LevelAccessor access, ServerLevel level)
	{
		synchronized(WRITE_LOCK)
		{
			Lockable lkb = findStored(bb, access);
			if(lkb == null)
				lkb = factory.get();
			return writeIntoChunks(lkb, access, level);
		}
	}

	// callers hold WRITE_LOCK
	private static boolean writeIntoChunks(Lockable lkb, LevelAccessor access, ServerLevel level)
	{
		ILockableHandler handler = LocksCapabilities.getHandler(level);
		boolean[] stored = new boolean[1];
		// A live chunk is handed to handler.add, which resolves every chunk of the bounding box itself, so the
		// hand-off must happen only once per lockable.
		boolean[] handedOff = new boolean[1];
		lkb.bb.getContainedChunks((x, z) ->
		{
			// Deliberately no fall back to a blocking fetch: null means "not readable right now" and the chunk
			// is simply left out.
			ChunkAccess chunk = LocksWorldAccess.chunkIfPresent(access, x, z);
			if(chunk == null)
				return false;
			if(chunk instanceof ImposterProtoChunk imposter)
			{
				// Must be tested before the plain ProtoChunk branch: an imposter IS a ProtoChunk, but its pending
				// list is never drained — the wrapped chunk was already built.
				LevelChunk wrapped = imposter.getWrapped();
				ILockableStorage storage = LocksCapabilities.getStorage(wrapped);
				if(storage != null && !contains(storage, lkb))
				{
					storage.add(lkb);
					if(handler != null)
						LocksThreadUtil.runOnServerThread(level.getServer(), () -> handler.registerChunkStorage(wrapped, storage, false));
					stored[0] = true;
				}
			}
			else if(chunk instanceof LevelChunk)
			{
				if(handler != null && !handedOff[0])
				{
					handedOff[0] = true;
					// The handler decides whether to accept it when that runs; here it only counts as handed over.
					stored[0] = true;
					LocksThreadUtil.runOnServerThread(level.getServer(), () -> handler.add(lkb));
				}
			}
			else if(chunk instanceof ILockableProvider provider)
			{
				List<Lockable> pending = provider.getLockables();
				synchronized(pending)
				{
					if(!pending.contains(lkb))
					{
						pending.add(lkb);
						stored[0] = true;
					}
				}
			}
			return false;
		});
		return stored[0];
	}

	// The lockable already stored for exactly this bounding box in a chunk the box touches, or null.
	// callers hold WRITE_LOCK
	@Nullable
	private static Lockable findStored(Cuboid6i bb, LevelAccessor access)
	{
		Lockable[] found = new Lockable[1];
		bb.getContainedChunks((x, z) ->
		{
			ChunkAccess chunk = LocksWorldAccess.chunkIfPresent(access, x, z);
			if(chunk == null)
				return false;
			if(chunk instanceof ImposterProtoChunk imposter)
				found[0] = findStored(LocksCapabilities.getStorage(imposter.getWrapped()), bb);
			else if(chunk instanceof LevelChunk)
				found[0] = findStored(LocksCapabilities.getStorage((LevelChunk) chunk), bb);
			else if(chunk instanceof ILockableProvider provider)
			{
				List<Lockable> pending = provider.getLockables();
				synchronized(pending)
				{
					for(Lockable lkb : pending)
						if(lkb.bb.equals(bb))
						{
							found[0] = lkb;
							break;
						}
				}
			}
			return found[0] != null;
		});
		return found[0];
	}

	@Nullable
	private static Lockable findStored(@Nullable ILockableStorage storage, Cuboid6i bb)
	{
		if(storage == null)
			return null;
		for(Lockable lkb : storage.snapshot())
			if(lkb.bb.equals(bb))
				return lkb;
		return null;
	}

	private static boolean contains(ILockableStorage storage, Lockable lkb)
	{
		for(Lockable stored : storage.snapshot())
			if(stored == lkb || stored.id == lkb.id)
				return true;
		return false;
	}
}
