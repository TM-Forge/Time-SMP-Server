package studio.timeandtime.claimmap.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.PortalLightGuard;

/**
 * กันจุดพอร์ทัลชิดขอบโลกด้วย fire charge — เหตุผลทั้งหมดที่ {@link PortalLightGuard}
 * (fire charge ยิงเป็น projectile ไม่ผ่านจุดนี้ แต่เป็นกรณีที่พบยากมาก
 * เพราะต้องมีเฟรมว่างชิดขอบอยู่แล้วให้ลูกไฟลอยเข้าไปพอดี)
 */
@Mixin(FireChargeItem.class)
public abstract class FireChargeBorderMixin {

	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void timesmp$guardPortalAtBorder(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		PortalLightGuard.check(context, cir);
	}
}
