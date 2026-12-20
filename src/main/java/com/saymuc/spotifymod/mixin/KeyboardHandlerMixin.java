package com.saymuc.spotifymod.mixin;

import com.saymuc.spotifymod.client.SpotifyKeys;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Receives real keyboard press/repeat/release before vanilla collapses conflicting mappings. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void spotifyMod$key(long window,int action,KeyEvent event,CallbackInfo ci) {
        Minecraft client=Minecraft.getInstance();
        if(window==client.getWindow().handle()&&SpotifyKeys.gameplayKey(client,action,event))ci.cancel();
    }
}
