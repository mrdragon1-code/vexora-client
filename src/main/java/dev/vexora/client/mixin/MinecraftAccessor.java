/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.ProfileResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ResourceLoadStateTracker;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.server.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.concurrent.CompletableFuture;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("fps")
    static int vexora$getFps() {
        return 0;
    }

    @Mutable
    @Accessor("user")
    void vexora$setUser(User session);

    @Accessor("reloadStateTracker")
    ResourceLoadStateTracker vexora$getReloadStateTracker();

    @Accessor("missTime")
    int vexora$getMissTime();

    @Accessor("missTime")
    void vexora$setMissTime(int attackCooldown);

    @Invoker("startAttack")
    boolean vexora$leftClick();

    @Mutable
    @Accessor("profileKeyPairManager")
    void vexora$setProfileKeyPairManager(ProfileKeyPairManager keys);

    @Mutable
    @Accessor("userApiService")
    void vexora$setUserApiService(UserApiService apiService);

    @Mutable
    @Accessor("skinManager")
    void vexora$setSkinManager(SkinManager skinProvider);

    @Mutable
    @Accessor("playerSocialManager")
    void vexora$setPlayerSocialManager(PlayerSocialManager socialInteractionsManager);

    @Mutable
    @Accessor("reportingContext")
    void vexora$setReportingContext(ReportingContext abuseReportContext);

    @Mutable
    @Accessor("profileFuture")
    void vexora$setProfileFuture(CompletableFuture<ProfileResult> future);

    @Mutable
    @Accessor("services")
    void vexora$setServices(Services apiServices);

    @Invoker("handleKeybinds")
    void vexora$handleInputEvents();
}
