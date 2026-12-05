package dev.spectronomy.cuelib.mixin;

import com.mojang.brigadier.CommandDispatcher;
import dev.spectronomy.cuelib.command.CueCommand;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** /cuelib, registered the same way on every loader */
@Mixin(Commands.class)
abstract class CommandsMixin {
    @Shadow @Final private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void cuelib$register(Commands.CommandSelection selection, CommandBuildContext context, CallbackInfo ci) {
        CueCommand.register(dispatcher);
    }
}
