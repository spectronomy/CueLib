package dev.spectronomy.cuelib.mixin;

import com.mojang.serialization.Lifecycle;
import dev.spectronomy.cuelib.api.Cue;
import net.minecraft.core.MappedRegistry;
//? if >=1.21
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * minecraft calls any world with a non-vanilla dimension "experimental" and asks yes/no when it's created.
 * the stage is an empty void that never generates anything, so here it counts as vanilla. other mods'
 * dimensions still get their warning, hiding that isn't our call
 */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
    @Inject(method = "bake", at = @At("RETURN"), cancellable = true)
    private void cuelib$stageIsVanilla(Registry<LevelStem> stems, CallbackInfoReturnable<WorldDimensions.Complete> cir) {
        WorldDimensions.Complete baked = cir.getReturnValue();
        Registry<LevelStem> dims = baked.dimensions();
        if (dims.registryLifecycle() == Lifecycle.stable() || dims.keySet().stream().noneMatch(Cue.STAGE.location()::equals)) return;
        // the same registry bake makes, just with the stage left out of the vanilla check
        MappedRegistry<LevelStem> fixed = new MappedRegistry<>(Registries.LEVEL_STEM, dims.size() == 4 ? Lifecycle.stable() : Lifecycle.experimental()); // 3 vanilla + the stage
        dims.holders().forEach(h -> {
            boolean stage = h.key().location().equals(Cue.STAGE.location());
            //? if >=1.21 {
            RegistrationInfo info = dims.registrationInfo(h.key()).orElse(RegistrationInfo.BUILT_IN);
            fixed.register(h.key(), h.value(), stage ? new RegistrationInfo(info.knownPackInfo(), Lifecycle.stable()) : info);
            //?} else
            /*fixed.register(h.key(), h.value(), stage ? Lifecycle.stable() : dims.lifecycle(h.value()));*/
        });
        cir.setReturnValue(new WorldDimensions.Complete(fixed.freeze(), baked.specialWorldProperty()));
    }
}
