package melonslise.locks.common.util;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

public final class ItemStackNbt
{
	private ItemStackNbt() {}

	/**
	 * The registries to encode or decode a lock stack against when a call site has none of its own.
	 *
	 * <p>Passing {@link RegistryAccess#EMPTY} is only safe for stacks whose components never name a registry
	 * entry. Enchantments do ({@code RegistryFixedCodec}), and in 1.21 they are a data-driven registry that
	 * exists only in a world's registry access — so an enchanted lock saved with the empty access cannot be
	 * encoded at all, and one decoded with it comes back as an empty stack. Prefer a provider you already hold
	 * ({@code level.registryAccess()}, the provider NeoForge hands to attachment serialisation) and use this
	 * only where none is available, such as the structure-template save/load hooks.
	 */
	public static HolderLookup.Provider fallbackRegistries()
	{
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		return server != null ? server.registryAccess() : RegistryAccess.EMPTY;
	}

	public static CompoundTag getCustomData(ItemStack stack)
	{
		CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		return data.copyTag();
	}

	public static void updateCustomData(ItemStack stack, java.util.function.Consumer<CompoundTag> updater)
	{
		CustomData.update(DataComponents.CUSTOM_DATA, stack, updater);
	}

	public static boolean contains(ItemStack stack, String key, int type)
	{
		CompoundTag tag = getCustomData(stack);
		return tag.contains(key, type);
	}

	public static ItemStack parse(HolderLookup.Provider provider, CompoundTag tag)
	{
		return ItemStack.parseOptional(provider, tag);
	}

	public static Tag save(HolderLookup.Provider provider, ItemStack stack)
	{
		return stack.saveOptional(provider);
	}
}
