package net.villagerchaos.mixin;
import net.minecraft.entity.passive.VillagerEntity;
import net.villagerchaos.ChaosAI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerEntity.class)
public abstract class VillagerEntityMixin {
    // In a village (another villager within 24 blocks) the normal brain is replaced by chaos.
    @Inject(method = "mobTick", at = @At("HEAD"), cancellable = true)
    private void vc$chaos(CallbackInfo ci) {
        if (ChaosAI.tick((VillagerEntity) (Object) this)) ci.cancel();
    }
}
