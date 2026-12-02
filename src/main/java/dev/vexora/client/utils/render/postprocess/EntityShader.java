package dev.vexora.client.utils.render.postprocess;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vexora.client.mixininterface.ILevelRenderer;
import net.minecraft.world.entity.Entity;

import static dev.vexora.client.VexoraClient.mc;

public abstract class EntityShader extends PostProcessShader {
    protected EntityShader(RenderPipeline pipeline) {
        super(pipeline);
    }

    public abstract boolean shouldDraw(Entity entity);

    @Override
    protected void preDraw() {
        ((ILevelRenderer) mc.levelRenderer).vexora$pushEntityOutlineFramebuffer(framebuffer);
    }

    @Override
    protected void postDraw() {
        ((ILevelRenderer) mc.levelRenderer).vexora$popEntityOutlineFramebuffer();
    }

    public void submitVertices() {
    }
}
