package de.bauloo.styles.mixin;

import de.bauloo.styles.StylesUiConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Extras > Hide My Armor: your own armor is not drawn. Only on your screen; other players' armor stays. */
@Mixin(ArmorFeatureRenderer.class)
public class HideMyArmorMixin {

    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void bauloo$hideMine(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, BipedEntityRenderState state,
                                 float limbAngle, float limbDistance, CallbackInfo ci) {
        if (!StylesUiConfig.hideMyArmor || !(state instanceof PlayerEntityRenderState player)) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && player.id == mc.player.getId()) {
            ci.cancel();
        }
    }
}
