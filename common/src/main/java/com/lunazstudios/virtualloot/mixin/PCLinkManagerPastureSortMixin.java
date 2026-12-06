package com.lunazstudios.virtualloot.mixin;

import com.cobblemon.mod.common.api.pasture.PastureLink;
import com.cobblemon.mod.common.api.pasture.PastureLinkManager;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.api.storage.pc.link.PCLinkManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PCLinkManager.class, remap = false)
public class PCLinkManagerPastureSortMixin {
    @Inject(method = "getPC", at = @At("RETURN"), cancellable = true)
    private void virtualloot$allowPasturePcOperations(ServerPlayer player, CallbackInfoReturnable<PCStore> cir) {
        if (cir.getReturnValue() != null || player == null || !player.isAlive()) {
            return;
        }
        PastureLink link = PastureLinkManager.getLinkByPlayer(player);
        if (link == null) {
            return;
        }
        if (!player.level().dimension().location().equals(link.getDimension())) {
            return;
        }
        BlockPos pos = link.getPos();
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 100.0) {
            return;
        }
        PCStore pc = link.getPC(player.registryAccess());
        if (pc != null) {
            cir.setReturnValue(pc);
        }
    }
}
