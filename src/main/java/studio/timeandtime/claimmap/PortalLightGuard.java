package studio.timeandtime.claimmap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * กันจุดพอร์ทัลชิดขอบโลกในมิติ overworld — ถ้าตำแหนงที่จะวางไฟ (ซึ่ง vanilla
 * จะแปลงเป็นพอร์ทัลทันทีผ่าน {@code BaseFireBlock#onPlace}) อยู่ห่างขอบน้อยกว่า
 * {@link #MIN_DISTANCE} บล็อก ให้ยกเลิกการจุดแล้วขึ้นเตือนในแชทแทน
 *
 * <p>เหตุผล: เบอร์ด้ามพอร์ทัลคำนวณพิกัด÷8 ไปฝั่งนรก — พอร์ทัลที่ขอบโลก (±15,000)
 * จะถูก vanilla clamp กลับมาโผล่ชิดขอบนรก (±1,864) พอดี ถ้าชิดกว่านั้นฝั่งนรกจะไม่มี
 * ที่สร้างพอร์ทัลใหม่ได้เลย ({@code Unable to create a portal} แล้วไม่เทเลพอร์ต)
 * ระยะ 256 บล็อกฝั่งโลก = 32 บล็อกฝั่งนรก พอให้ vanilla หาที่วางพอร์ทัลได้เสมอ
 *
 * <p>เช็คเฉพาะตอน "จุด" ด้วย flint&amp;steel / fire charge — การวางเฟรมอบิเดียน
 * ตามปกติไม่ถูกแตะต้อง และพอร์ทัลที่ห่างพอใช้งานได้ตามเดิมทุกประการ
 */
public final class PortalLightGuard {

	/** ระยะห่างขั้นต่ำจากขอบโลกที่ยังจุดพอร์ทัลได้ (บล็อก) */
	public static final int MIN_DISTANCE = 256;

	private PortalLightGuard() {
	}

	/**
	 * เรียกจาก HEAD ของ {@code FlintAndSteelItem#useOn} / {@code FireChargeItem#useOn}
	 * ถ้าการคลิกนี้ "กำลังจะจุดพอร์ทัลชิดขอบ" → ส่งข้อความเตือน + คืน FAIL
	 * (server จะส่ง block update กลับแก้ prediction ฝั่ง client เอง — ไม่มี ghost block)
	 */
	public static void check(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		var player = context.getPlayer();
		var level = context.getLevel();
		if (player == null || !(level instanceof ServerLevel server)) return;
		if (server.dimension() != Level.OVERWORLD) return;

		// campfire / candle / candle cake = คนละกรณีกับพอร์ทัล — ปล่อยให้ vanilla จุดเอง
		var clickedState = level.getBlockState(context.getClickedPos());
		if (CampfireBlock.canLight(clickedState) || CandleBlock.canLight(clickedState)
				|| CandleCakeBlock.canLight(clickedState)) {
			return;
		}

		// จุดที่ไฟจะถูกวาง = หน้าบล็อกที่คลิก (ตรงกับที่ vanilla คำนวณใน useOn)
		BlockPos firePos = context.getClickedPos().relative(context.getClickedFace());

		// ผ่าน 2 เงื่อนไขนี้ = vanilla จะวางไฟแล้วแปลงเป็นพอร์ทัลทันทีจริง ๆ
		if (!BaseFireBlock.canBePlacedAt(level, firePos, context.getHorizontalDirection())) return;
		if (PortalShape.findEmptyPortalShape(level, firePos, Direction.Axis.X).isEmpty()) return;

		// ระยะห่างจากขอบโลก = ระยะถึงขอบที่ใกล้ที่สุด (ติดลบ = อยู่นอกขอบ)
		WorldBorder border = server.getWorldBorder();
		double distance = Math.min(
				Math.min(firePos.getX() - border.getMinX(), border.getMaxX() - firePos.getX()),
				Math.min(firePos.getZ() - border.getMinZ(), border.getMaxZ() - firePos.getZ()));
		if (distance >= MIN_DISTANCE) return;

		player.sendSystemMessage(Component.literal(
				"§c[พอร์ทัล] จุดพอร์ทัลไม่ได้ — ตำแหนงนี้ห่างขอบโลกเพียง §f" + (int) distance
						+ " §cบล็อก §7(ต้องห่างอย่างน้อย §f" + MIN_DISTANCE + " §cบล็อก)"));
		cir.setReturnValue(InteractionResult.FAIL);
	}
}
