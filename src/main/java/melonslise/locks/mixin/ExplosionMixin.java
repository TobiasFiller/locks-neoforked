package melonslise.locks.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import melonslise.locks.common.util.LocksUtil;
import net.minecraft.world.level.Explosion;

/**
 * Stops wind charges from opening locked blocks.
 *
 * A wind charge explodes with BlockInteraction.TRIGGER_BLOCK, which populates Explosion#toBlow and
 * then calls BlockState#onExplosionHit on each position in finalizeExplosion. That path toggles doors,
 * trapdoors, fence gates, buttons, levers, bells and candles directly, bypassing both DoorBlock#setOpen
 * (the entity/AI guard) and the explosion resistance boost in ExplosionDamageCalculatorMixin (which
 * only applies to explosions that actually calculate block resistance, not TRIGGER_BLOCK).
 *
 * Filtering toBlow at the HEAD of finalizeExplosion is the single choke point for every wind-charge
 * triggered block, including modded ones. canTriggerBlocks() is true only for TRIGGER_BLOCK on the
 * logical server, so TNT, creeper and other breaking explosions keep their normal behavior (they go
 * through the damage calculator / break protection elsewhere). Filtering before vanilla iterates
 * toBlow also removes the locked positions from the ClientboundExplodePacket's toBlow list, so the
 * client never sees a break/particles effect on a protected block.
 *
 * Uses LocksUtil#locked so enforcement consumes the same "locked" truth as every other protection.
 * Server-only for the same reason as DoorBlockMixin: the client's lockable mirror can be stale, and
 * canTriggerBlocks() is already false on the client.
 */
@Mixin(Explosion.class)
public class ExplosionMixin
{
	@Inject(at = @At("HEAD"), method = "finalizeExplosion(Z)V", remap = false)
	private void finalizeExplosion(boolean spawnParticles, CallbackInfo ci)
	{
		Explosion self = (Explosion)(Object)this;
		if(self.level.isClientSide || !self.canTriggerBlocks())
			return;
		self.getToBlow().removeIf(pos -> LocksUtil.locked(self.level, pos));
	}
}
