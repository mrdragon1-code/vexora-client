/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.renderer.text;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import dev.vexora.client.renderer.MeshBuilder;
import dev.vexora.client.renderer.Texture;
import dev.vexora.client.utils.Utils;
import dev.vexora.client.utils.render.FontUtils;
import dev.vexora.client.utils.render.color.Color;
import org.lwjgl.BufferUtils;
import org.lwjgl.stb.*;
import org.lwjgl.system.MemoryStack;

import java.lang.ref.Reference;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

public class Font {
    public final Texture texture;
    private final int height;
    private final float scale;
    private final float ascent;
    private final Int2ObjectOpenHashMap<CharData> charMap = new Int2ObjectOpenHashMap<>();
    private static final int size = 2048;
    // Comfortaa lends Greek, Cyrillic and a few signs to the faces that lack them. Kept for good: stb reads it
    // through a bare address, which does not keep the buffer alive
    private static final ByteBuffer fallback = readBuiltin("Comfortaa");

    private static ByteBuffer readBuiltin(String name) {
        byte[] bytes = Utils.readBytes(FontUtils.builtinFontStream(name));
        return BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
    }

    public Font(ByteBuffer buffer, int height) {
        this.height = height;

        // Initialize font
        STBTTFontinfo fontInfo = STBTTFontinfo.create();
        STBTruetype.stbtt_InitFont(fontInfo, buffer);

        // Allocate buffers
        ByteBuffer bitmap = BufferUtils.createByteBuffer(size * size);
        STBTTPackedchar.Buffer[] cdata = {
            STBTTPackedchar.create(95), // Basic Latin
            STBTTPackedchar.create(96), // Latin 1 Supplement
            STBTTPackedchar.create(128), // Latin Extended-A
            STBTTPackedchar.create(144), // Greek and Coptic
            STBTTPackedchar.create(256), // Cyrillic
            STBTTPackedchar.create(1) // infinity symbol
        };

        // create and initialise packing context
        STBTTPackContext packContext = STBTTPackContext.create();
        STBTruetype.stbtt_PackBegin(packContext, bitmap, size, size, 0 ,1);
        // For a missing character stb copies a stand-in from the same position in its range. In a shorter range that
        // position lies outside the buffer, which can crash the game (Rajdhani, at the infinity symbol)
        STBTruetype.stbtt_PackSetSkipMissingCodepoints(packContext, true);

        // create the pack range, populate with the specific packing ranges
        STBTTPackRange.Buffer packRange = STBTTPackRange.create(cdata.length);
        packRange.put(STBTTPackRange.create().set(height, 32, null, 95, cdata[0], (byte) 2, (byte) 2));
        packRange.put(STBTTPackRange.create().set(height, 160, null, 96, cdata[1], (byte) 2, (byte) 2));
        packRange.put(STBTTPackRange.create().set(height, 256, null, 128, cdata[2], (byte) 2, (byte) 2));
        packRange.put(STBTTPackRange.create().set(height, 880, null, 144, cdata[3], (byte) 2, (byte) 2));
        packRange.put(STBTTPackRange.create().set(height, 1024, null, 256, cdata[4], (byte) 2, (byte) 2));
        packRange.put(STBTTPackRange.create().set(height, 8734, null, 1, cdata[5], (byte) 2, (byte) 2)); // lol
        packRange.flip();

        // write and finish
        STBTruetype.stbtt_PackFontRanges(packContext, buffer, 0, packRange);

        STBTTFontinfo fallbackInfo = STBTTFontinfo.create();
        STBTruetype.stbtt_InitFont(fallbackInfo, fallback);

        IntArrayList borrowed = new IntArrayList();
        for (int i = 0; i < cdata.length; i++) {
            int offset = packRange.get(i).first_unicode_codepoint_in_range();

            for (int codepoint = offset; codepoint < offset + cdata[i].capacity(); codepoint++) {
                if (STBTruetype.stbtt_FindGlyphIndex(fontInfo, codepoint) == 0 && STBTruetype.stbtt_FindGlyphIndex(fallbackInfo, codepoint) != 0) {
                    borrowed.add(codepoint);
                }
            }
        }

        IntBuffer borrowedCodepoints = BufferUtils.createIntBuffer(borrowed.size());
        borrowed.forEach(borrowedCodepoints::put);
        borrowedCodepoints.flip();
        STBTTPackedchar.Buffer borrowedData = STBTTPackedchar.create(borrowed.size());

        if (!borrowed.isEmpty()) {
            STBTTPackRange.Buffer borrowedRange = STBTTPackRange.create(1);
            borrowedRange.put(STBTTPackRange.create().set(matchingHeight(fontInfo, fallbackInfo, height), 0, borrowedCodepoints, borrowed.size(), borrowedData, (byte) 2, (byte) 2));
            borrowedRange.flip();
            STBTruetype.stbtt_PackFontRanges(packContext, fallback, 0, borrowedRange);
            // stb reaches the list of characters only through the address the range holds
            Reference.reachabilityFence(borrowedCodepoints);
            Reference.reachabilityFence(borrowedRange);
        }

        STBTruetype.stbtt_PackEnd(packContext);

        // Create texture object and get font scale
        texture = new Texture(size, size, GpuFormat.R8_UNORM, FilterMode.LINEAR, FilterMode.LINEAR);
        texture.upload(bitmap);
        scale = STBTruetype.stbtt_ScaleForPixelHeight(fontInfo, height);

        // Get font vertical ascent
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer ascent = stack.mallocInt(1);
            STBTruetype.stbtt_GetFontVMetrics(fontInfo, ascent, null, null);
            this.ascent = ascent.get(0);
        }

        for (int i = 0; i < cdata.length; i++) {
            STBTTPackedchar.Buffer cbuf = cdata[i];
            int offset = packRange.get(i).first_unicode_codepoint_in_range();

            for (int j = 0; j < cbuf.capacity(); j++) {
                // A character the font does not have is not taken from it
                if (j + offset != ' ' && STBTruetype.stbtt_FindGlyphIndex(fontInfo, j + offset) == 0) continue;

                put(j + offset, cbuf.get(j));
            }
        }

        // What neither face has, or what did not fit the texture, is drawn as a space
        for (int i = 0; i < borrowed.size(); i++) {
            STBTTPackedchar packedChar = borrowedData.get(i);
            if (packedChar.xadvance() > 0) put(borrowed.getInt(i), packedChar);
        }
    }

    /** The pixel height at which the capitals of the fallback are as tall as those of the first face. */
    private static float matchingHeight(STBTTFontinfo font, STBTTFontinfo fallback, int height) {
        float own = capitalHeight(font, height);
        float other = capitalHeight(fallback, height);
        return own > 0 && other > 0 ? height * own / other : height;
    }

    private static float capitalHeight(STBTTFontinfo font, int height) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer top = stack.mallocInt(1);
            if (!STBTruetype.stbtt_GetCodepointBox(font, 'H', null, null, null, top)) return 0;
            return top.get(0) * STBTruetype.stbtt_ScaleForPixelHeight(font, height);
        }
    }

    private void put(int codepoint, STBTTPackedchar packedChar) {
        float ipw = 1f / size; // pixel width and height
        float iph = 1f / size;

        charMap.put(codepoint, new CharData(
            packedChar.xoff(),
            packedChar.yoff(),
            packedChar.xoff2(),
            packedChar.yoff2(),
            packedChar.x0() * ipw,
            packedChar.y0() * iph,
            packedChar.x1() * ipw,
            packedChar.y1() * iph,
            packedChar.xadvance()
        ));
    }

    public double getWidth(String string, int length) {
        double width = 0;

        for (int i = 0; i < length; i++) {
            int cp = string.charAt(i);
            CharData c = charMap.get(cp);
            if (c == null) c = charMap.get(32);

            width += c.xAdvance;
        }

        return width;
    }

    public int getHeight() {
        return height;
    }

    public double render(MeshBuilder mesh, String string, double x, double y, Color color, double scale) {
        y += ascent * this.scale * scale;

        int length = string.length();
        mesh.ensureCapacity(length * 4, length * 6);

        for (int i = 0; i < length; i++) {
            int cp = string.charAt(i);
            CharData c = charMap.get(cp);
            if (c == null) c = charMap.get(32);

            mesh.quad(
                mesh.vec2(x + c.x0 * scale, y + c.y0 * scale).vec2(c.u0, c.v0).color(color).next(),
                mesh.vec2(x + c.x0 * scale, y + c.y1 * scale).vec2(c.u0, c.v1).color(color).next(),
                mesh.vec2(x + c.x1 * scale, y + c.y1 * scale).vec2(c.u1, c.v1).color(color).next(),
                mesh.vec2(x + c.x1 * scale, y + c.y0 * scale).vec2(c.u1, c.v0).color(color).next()
            );

            x += c.xAdvance * scale;
        }

        return x;
    }

    private record CharData(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float xAdvance) {}
}
