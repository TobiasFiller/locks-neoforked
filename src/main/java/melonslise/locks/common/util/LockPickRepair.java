package melonslise.locks.common.util;

/**
 * Durability arithmetic for combining two damaged lock picks.
 *
 * Vanilla repairs two damaged tools by adding their remaining durability plus a 5% bonus of the
 * item's maximum, then capping the result at the maximum. Keeping the formula pure makes it
 * testable without an {@code ItemStack} or a running game.
 */
public final class LockPickRepair
{
	public static final int BONUS_PERCENT = 5;

	private LockPickRepair() {}

	/**
	 * Returns the damage value a combined pick should carry.
	 *
	 * @param maxDamage the pick's maximum durability (0 for an unbreakable pick)
	 * @param damageA   wear of the first pick
	 * @param damageB   wear of the second pick
	 */
	public static int combineDamage(int maxDamage, int damageA, int damageB)
	{
		if(maxDamage <= 0)
			return 0;
		long remainingA = Math.max(0, maxDamage - Math.max(0, damageA));
		long remainingB = Math.max(0, maxDamage - Math.max(0, damageB));
		long remaining = remainingA + remainingB + (long) maxDamage * BONUS_PERCENT / 100L;
		if(remaining >= maxDamage)
			return 0;
		return maxDamage - (int) remaining;
	}
}
