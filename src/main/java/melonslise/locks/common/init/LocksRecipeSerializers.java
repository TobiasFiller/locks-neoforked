package melonslise.locks.common.init;

import net.minecraft.core.registries.BuiltInRegistries;
import melonslise.locks.Locks;
import melonslise.locks.common.recipe.KeyRecipe;
import melonslise.locks.common.recipe.LockPickRepairRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class LocksRecipeSerializers
{
	public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(BuiltInRegistries.RECIPE_SERIALIZER, Locks.ID);

	public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<KeyRecipe>> KEY = RECIPE_SERIALIZERS.register("crafting_key", () -> new SimpleCraftingRecipeSerializer<>(KeyRecipe::new));
	public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<LockPickRepairRecipe>> LOCK_PICK_REPAIR = RECIPE_SERIALIZERS.register("crafting_lock_pick_repair", () -> new SimpleCraftingRecipeSerializer<>(LockPickRepairRecipe::new));

	private LocksRecipeSerializers() {}

	public static void register(IEventBus modBus)
	{
		RECIPE_SERIALIZERS.register(modBus);
	}
}
