/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.systems.modules.movement;

import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.settings.DoubleSetting;
import dev.vexora.client.settings.Setting;
import dev.vexora.client.settings.SettingGroup;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.phys.Vec3;

public class Spider extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("climb-speed")
        .description("The speed you go up blocks.")
        .defaultValue(0.2)
        .min(0.0)
        .build()
    );

    public Spider() {
        super(Categories.Movement, "spider", "Allows you to climb walls like a spider.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!mc.player.horizontalCollision) return;

        Vec3 velocity = mc.player.getDeltaMovement();
        if (velocity.y >= 0.2) return;

        mc.player.setDeltaMovement(velocity.x, speed.get(), velocity.z);
    }
}
