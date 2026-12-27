package melonslise.locks.common.recipe;

import melonslise.locks.common.init.LocksRecipeSerializers;
import melonslise.locks.common.item.LockPickItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Combines two worn lock picks of the same type, mirroring vanilla's {@code RepairItemRecipe}.
 *
 * Lock picks store wear in custom data instead of vanilla durability, so the vanilla tool-repair
 * recipe never sees them as damageable and refuses to combine them.
 */
public class LockPickRepairRecipe extends CustomRecipe
{
	public LockPickRepairRecipe(CraftingBookCategory category)
	{
		super(category);
	}

	private static ItemStack[] getItemsToCombine(CraftingInput inv)
	{
		ItemStack first = ItemStack.EMPTY;
		ItemStack second = ItemStack.EMPTY;
		for(int a = 0; a < inv.size(); ++a)
		{
			ItemStack stack = inv.getItem(a);
			if(stack.isEmpty())
				continue;
			if(first.isEmpty())
				first = stack;
			else if(second.isEmpty())
				second = stack;
			else
				return null;
		}
		return !first.isEmpty() && !second.isEmpty() && LockPickItem.canCombine(first, second)
			? new ItemStack[] { first, second } : null;
	}

	@Override
	public boolean matches(CraftingInput inv, Level world)
	{
		return getItemsToCombine(inv) != null;
	}

	@Override
	public ItemStack assemble(CraftingInput inv, HolderLookup.Provider provider)
	{
		ItemStack[] items = getItemsToCombine(inv);
		return items == null ? ItemStack.EMPTY : LockPickItem.combine(items[0], items[1]);
	}

	@Override
	public boolean canCraftInDimensions(int x, int y)
	{
		return x * y >= 2;
	}

	@Override
	public RecipeSerializer<?> getSerializer()
	{
		return LocksRecipeSerializers.LOCK_PICK_REPAIR.get();
	}
}
