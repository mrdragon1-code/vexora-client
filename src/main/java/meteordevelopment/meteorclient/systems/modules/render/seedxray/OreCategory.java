/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package meteordevelopment.meteorclient.systems.modules.render.seedxray;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Material groups used for marking predicted ores. Every group knows its blocks and the base block the ore replaced at
 * generation time, which is what the simulator has to see instead of the ore when it replays world generation.
 */
public enum OreCategory {
    COAL("coal", "Coal", 0x4D4D4D, Blocks.STONE, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
    IRON("iron", "Iron", 0xD8AF93, Blocks.STONE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK),
    COPPER("copper", "Copper", 0xE77C56, Blocks.STONE, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.RAW_COPPER_BLOCK),
    GOLD("gold", "Gold", 0xFFD700, Blocks.STONE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
    REDSTONE("redstone", "Redstone", 0xFF2A2A, Blocks.STONE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
    LAPIS("lapis", "Lapis", 0x2E5BFF, Blocks.STONE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
    DIAMOND("diamond", "Diamond", 0x33E6FF, Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
    EMERALD("emerald", "Emerald", 0x17DD62, Blocks.STONE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
    NETHER_GOLD("nether-gold", "Nether Gold", 0xFFB300, Blocks.NETHERRACK, Blocks.NETHER_GOLD_ORE),
    NETHER_QUARTZ("nether-quartz", "Nether Quartz", 0xEFE6E0, Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE),
    ANCIENT_DEBRIS("ancient-debris", "Ancient Debris", 0xB5651D, Blocks.NETHERRACK, Blocks.ANCIENT_DEBRIS);

    public final String settingName;
    public final String title;
    public final int rgb;
    private final Block baseBlock;
    private final Block[] blocks;

    private static final Map<Block, OreCategory> BY_BLOCK = new HashMap<>();
    private static final Map<Block, Block> BASE_OF_BLOCK = new HashMap<>();

    static {
        for (OreCategory category : values()) {
            for (Block block : category.blocks) {
                BY_BLOCK.put(block, category);
                // Deepslate variants were generated inside deepslate, everything else inside the category base block.
                BASE_OF_BLOCK.put(block, isDeepslateVariant(block) ? Blocks.DEEPSLATE : category.baseBlock);
            }
        }
    }

    OreCategory(String settingName, String title, int rgb, Block baseBlock, Block... blocks) {
        this.settingName = settingName;
        this.title = title;
        this.rgb = rgb;
        this.baseBlock = baseBlock;
        this.blocks = blocks;
    }

    public static @Nullable OreCategory of(Block block) {
        return BY_BLOCK.get(block);
    }

    public static @Nullable OreCategory of(BlockState state) {
        return BY_BLOCK.get(state.getBlock());
    }

    /**
     * The block world generation saw at this position before any tracked ore was placed there. Anything that is not a
     * tracked ore is returned unchanged.
     */
    public static BlockState generationBase(BlockState state) {
        Block base = BASE_OF_BLOCK.get(state.getBlock());
        return base == null ? state : base.defaultBlockState();
    }

    private static boolean isDeepslateVariant(Block block) {
        return block == Blocks.DEEPSLATE_COAL_ORE || block == Blocks.DEEPSLATE_IRON_ORE || block == Blocks.DEEPSLATE_COPPER_ORE
            || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE
            || block == Blocks.DEEPSLATE_DIAMOND_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE;
    }
}
