package melonslise.locks.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LockPickRepairTest
{
	@Test
	void pristinePicksStayPristine()
	{
		assertEquals(0, LockPickRepair.combineDamage(96, 0, 0));
	}

	@Test
	void remainingDurabilityAddsUp()
	{
		// 48 + 48 remaining plus a 5% bonus (4) fills the pick completely.
		assertEquals(0, LockPickRepair.combineDamage(96, 48, 48));
	}

	@Test
	void bonusIsFivePercentOfMaximum()
	{
		// 40 + 40 remaining, plus 5, leaves 15 damage.
		assertEquals(15, LockPickRepair.combineDamage(100, 60, 60));
	}

	@Test
	void resultNeverExceedsMaximum()
	{
		assertEquals(0, LockPickRepair.combineDamage(96, 30, 40));
	}

	@Test
	void severelyWornPicksKeepCombinedWear()
	{
		assertEquals(90, LockPickRepair.combineDamage(96, 95, 95));
	}

	@Test
	void unbreakablePicksHaveNoDamage()
	{
		assertEquals(0, LockPickRepair.combineDamage(0, 10, 10));
	}

	@Test
	void negativeDamageIsTreatedAsPristine()
	{
		assertEquals(0, LockPickRepair.combineDamage(96, -10, -10));
	}
}
