package melonslise.locks.common.init;

import net.minecraft.core.registries.BuiltInRegistries;
import melonslise.locks.Locks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class LocksSoundEvents
{
	/**
	 * Hard ceiling, in blocks, on how far any Locks sound travels. Fixed-range events pin the server's
	 * broadcast radius independently of the playback volume — a variable-range event scales its radius
	 * with volume, which lets loud or volume-boosted sounds leak far beyond the lock. Combined with the
	 * smaller attenuation_distance in sounds.json, lock sounds fade out before reaching this boundary.
	 */
	public static final float LOCK_SOUND_RANGE = 8f;

	public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, Locks.ID);

	public static final DeferredHolder<SoundEvent, SoundEvent>
		KEY_RING = add("key_ring"),
		LOCK_CLOSE = add("lock.close"),
		LOCK_OPEN = add("lock.open"),
		LOCK_RATTLE = add("lock.rattle"),
		PIN_FAIL = add("pin.fail"),
		PIN_MATCH = add("pin.match"),
		SHOCK = add("shock");

	private LocksSoundEvents() {}

	public static void register(IEventBus modBus)
	{
		SOUND_EVENTS.register(modBus);
	}

	public static DeferredHolder<SoundEvent, SoundEvent> add(String name)
	{
		return SOUND_EVENTS.register(name, () -> SoundEvent.createFixedRangeEvent(ResourceLocation.fromNamespaceAndPath(Locks.ID, name), LOCK_SOUND_RANGE));
	}
}
