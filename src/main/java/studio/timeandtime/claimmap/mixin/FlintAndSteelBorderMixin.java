package studio.timeandtime.claimmap.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.PortalLightGuard;

/**
 * กันจุดพอร์ทัลชิดขอบโลกด้วย flint&amp;steel — ดูเหตุผลทั้งหมดที่
 * {@link PortalLightGuard}
 */
@Mixin(FlintAndSteelItem.class)
public abstract class FlintAndSteelBorderMixin {

	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void timesmp$guardPortalAtBorder(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		PortalLightGuard.check(context, cir);
	}
}
