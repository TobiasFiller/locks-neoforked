package melonslise.locks.common.util;

import java.util.concurrent.atomic.AtomicBoolean;

import melonslise.locks.Locks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class LockableInfo
{
	public final Cuboid6i bb;
	public final Lock lock;
	public final Transform tr;
	public final ItemStack stack;
	public final int id;

	// The lock and the stack are copied, never aliased: a template captured from the world would otherwise share
	// its Lock object (and its combo array) with the live lockable it was read from, so every placement of that
	// template and the original would all be the same mutable lock.
	public LockableInfo(Cuboid6i bb, Lock lock, Transform tr, ItemStack stack, int id)
	{
		this.bb = bb;
		this.lock = lock.copy();
		this.tr = tr;
		this.stack = stack.copy();
		this.id = id;
	}

	// Guards the empty-stack warning so it is logged once per session, not once per generated structure.
	private static final AtomicBoolean EMPTY_STACK_WARNED = new AtomicBoolean(false);

	/**
	 * A template entry whose lock stack did not survive being saved and loaded has nothing to put on the chest.
	 * Storing it anyway would leave an invisible lockable that blocks the chest until the chunk reloads and
	 * drops it ("empty lock stack"). Logs the problem once; the caller skips the lockable.
	 */
	public static void warnEmptyStack(Cuboid6i bb)
	{
		if(EMPTY_STACK_WARNED.compareAndSet(false, true))
			Locks.LOGGER.warn("A structure template lock at {} has no lock item (its stack could not be saved or loaded), so no lock is placed there. This message is logged once.", bb);
	}

	public static LockableInfo fromNbt(CompoundTag nbt)
	{
		int trIdx = nbt.getByte(Lockable.KEY_TRANSFORM) & 0xFF;
		Transform[] transforms = Transform.values();
		Transform tr = trIdx < transforms.length ? transforms[trIdx] : transforms[0];
		// No registry provider is in reach here (a template is loaded with only a block holder getter), so the
		// running server's registries stand in. An empty access would turn any enchanted lock into an empty stack.
		return new LockableInfo(Cuboid6i.fromNbt(nbt.getCompound(Lockable.KEY_BB)), Lock.fromNbt(nbt.getCompound(Lockable.KEY_LOCK)), tr, ItemStackNbt.parse(ItemStackNbt.fallbackRegistries(), nbt.getCompound(Lockable.KEY_STACK)), nbt.getInt(Lockable.KEY_ID));
	}

	public static CompoundTag toNbt(LockableInfo lkb)
	{
		CompoundTag nbt = new CompoundTag();
		nbt.put(Lockable.KEY_BB, Cuboid6i.toNbt(lkb.bb));
		nbt.put(Lockable.KEY_LOCK, Lock.toNbt(lkb.lock));
		nbt.putByte(Lockable.KEY_TRANSFORM, (byte) lkb.tr.ordinal());
		nbt.put(Lockable.KEY_STACK, ItemStackNbt.save(ItemStackNbt.fallbackRegistries(), lkb.stack));
		nbt.putInt(Lockable.KEY_ID, lkb.id);
		return nbt;
	}
}
