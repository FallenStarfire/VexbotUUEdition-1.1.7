package com.example.nullarmy.mixin;

import com.example.nullarmy.SoldierKit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * VexBot 3.2.0 VexBotCommand:
 *  - nullPortalSpawn(source, pos, count, ?, shape, kitCode): a blank kitCode means "default null-soldier kit".
 *    If a soldier kit is configured with /vexbot null config soldierkit, use it instead of the default.
 *  - buildCommanderNames(): names "____a____".."____z____" + "_________". Make the middle letter a capital.
 */
@Pseudo
@Mixin(targets = "vexbot.command.VexBotCommand", remap = false)
public class NullSoldierKitMixin {

    @ModifyVariable(method = "nullPortalSpawn", at = @At("HEAD"), argsOnly = true, index = 5, remap = false)
    private static String vexbotplus$soldierKit(String kitCode) {
        boolean blank = kitCode == null || kitCode.isBlank();
        String configured = SoldierKit.get();
        return (blank && !configured.isEmpty()) ? configured : kitCode;
    }

    @Inject(method = "buildCommanderNames", at = @At("RETURN"), cancellable = true, remap = false)
    private static void vexbotplus$bigLetters(CallbackInfoReturnable<String[]> cir) {
        String[] in = cir.getReturnValue();
        String[] out = new String[in.length];
        for (int i = 0; i < in.length; i++) out[i] = in[i].toUpperCase(java.util.Locale.ROOT);
        cir.setReturnValue(out);
    }
}
