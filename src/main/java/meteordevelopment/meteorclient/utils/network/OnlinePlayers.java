/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.utils.network;

/**
 * Upstream reported every client start and exit to a central server. Vexora sends nothing: both methods are kept so the
 * existing call sites stay valid, and they intentionally do nothing.
 */
public class OnlinePlayers {
    private OnlinePlayers() {
    }

    public static void update() {
    }

    public static void leave() {
    }
}
