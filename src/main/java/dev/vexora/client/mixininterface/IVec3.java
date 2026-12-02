/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.mixininterface;

import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

@SuppressWarnings("UnusedReturnValue")
public interface IVec3 {
    Vec3 vexora$set(double x, double y, double z);

    default Vec3 vexora$set(Vec3i vec) {
        return vexora$set(vec.getX(), vec.getY(), vec.getZ());
    }

    default Vec3 vexora$set(Vector3d vec) {
        return vexora$set(vec.x, vec.y, vec.z);
    }

    default Vec3 vexora$set(Vec3 pos) {
        return vexora$set(pos.x, pos.y, pos.z);
    }

    Vec3 vexora$setXZ(double x, double z);

    Vec3 vexora$setY(double y);
}
