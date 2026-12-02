/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.systems.modules.movement;

import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.mixin.LivingEntityAccessor;
import dev.vexora.client.settings.BoolSetting;
import dev.vexora.client.settings.DoubleSetting;
import dev.vexora.client.settings.Setting;
import dev.vexora.client.settings.SettingGroup;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.systems.modules.world.Timer;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.phys.Vec3;

public class FastClimb extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> timerMode = sgGeneral.add(new BoolSetting.Builder()
        .name("timer-mode")
        .description("Use timer.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("climb-speed")
        .description("Your climb speed.")
        .defaultValue(0.2872)
        .min(0.0)
        .visible(() -> !timerMode.get())
        .build()
    );

    private final Setting<Double> timer = sgGeneral.add(new DoubleSetting.Builder()
        .name("timer")
        .description("The timer value for Timer.")
        .defaultValue(1.436)
        .min(1)
        .sliderMin(1)
        .visible(timerMode::get)
        .build()
    );

    private boolean hasTimerOverride;

    public FastClimb() {
        super(Categories.Movement, "fast-climb", "Allows you to climb faster.");
    }

    @Override
    public void onActivate() {
        hasTimerOverride = false;
    }

    @Override
    public void onDeactivate() {
        resetTimer();
    }

    @EventHandler
    private void onPreTick(TickEvent.Pre event) {
        if (timerMode.get() && climbing()) {
            hasTimerOverride = true;
            Modules.get().get(Timer.class).setOverride(timer.get());
        } else {
            resetTimer();
        }
    }

    private void resetTimer() {
        if (!hasTimerOverride) return;

        Modules.get().get(Timer.class).setOverride(Timer.OFF);
        hasTimerOverride = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!timerMode.get() && climbing()) {
            Vec3 velocity = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(velocity.x, speed.get(), velocity.z);
        }
    }

    private boolean climbing() {
        return (mc.player.horizontalCollision || ((LivingEntityAccessor) mc.player).vexora$isJumping()) && (mc.player.onClimbable() || mc.player.getInBlockState().is(Blocks.POWDER_SNOW) && PowderSnowBlock.canEntityWalkOnPowderSnow(mc.player));
    }
}
