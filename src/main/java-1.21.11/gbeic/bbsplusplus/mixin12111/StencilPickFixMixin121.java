package gbeic.bbsplusplus.mixin12111;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.textures.GpuTexture;
import gbeic.bbsplusplus.BBSPlusPlusMod;
import mchorse.bbs_mod.client.render.picker.BBSPickerRenderer;
import mchorse.bbs_mod.graphics.ModelPreviewRenderer;
import mchorse.bbs_mod.graphics.PixelPackState;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import net.minecraft.client.texture.GlTexture;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL45;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.FloatBuffer;

/**
 * Keeps the picker aligned with the editor viewport and retries empty reads from the stencil texture.
 */
@Mixin(value = StencilFormFramebuffer.class, remap = false)
public abstract class StencilPickFixMixin121
{
    @Shadow
    private int index;

    @Shadow
    private int gpuWidth;

    @Shadow
    private int gpuHeight;

    @Shadow
    private GpuTexture colorTexture;

    @Unique
    private boolean bbspp$projectionInstalled;

    @Unique
    private static boolean bbspp$loggedDirectError;

    @Unique
    private static FloatBuffer bbspp$directBuffer;

    /** picking pass 开始前的 scissor 状态，unbind 时原样恢复。 */
    @Unique
    private static final ThreadLocal<Boolean> bbspp$savedScissor = new ThreadLocal<>();

    @Inject(method = "apply()V", at = @At("HEAD"), remap = false, require = 0)
    private void bbspp$disableScissor(CallbackInfo ci)
    {
        boolean was = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        bbspp$savedScissor.set(was);

        if (was)
        {
            GlStateManager._disableScissorTest();
        }
    }

    @Inject(method = "apply()V", at = @At("RETURN"), remap = false, require = 0)
    private void bbspp$bindPreviewProjection(CallbackInfo ci)
    {
        Matrix4f projection = ModelPreviewRenderer.PROJECTION;

        if (projection != null && BBSPickerRenderer.getProjectionOverride() == null)
        {
            BBSPickerRenderer.setProjectionOverride(projection);
            this.bbspp$projectionInstalled = true;
        }
    }

    @Inject(method = "unbind()V", at = @At("RETURN"), remap = false, require = 0)
    private void bbspp$restorePreviewProjection(CallbackInfo ci)
    {
        if (this.bbspp$projectionInstalled)
        {
            this.bbspp$projectionInstalled = false;
            BBSPickerRenderer.setProjectionOverride(null);
        }

        Boolean was = bbspp$savedScissor.get();

        if (was != null)
        {
            bbspp$savedScissor.remove();

            if (was)
            {
                GlStateManager._enableScissorTest();
            }
        }
    }

    @Inject(method = "pick(IIII)V", at = @At("RETURN"), remap = false, require = 0)
    private void bbspp$fallbackPick(int x, int y, int radius, int handleMax, CallbackInfo ci)
    {
        if (this.index != 0 || radius <= 0)
        {
            return;
        }

        if (this.colorTexture instanceof GlTexture glTexture)
        {
            bbspp$readTextureDirect(glTexture, x, y, radius, handleMax);
        }
    }

    @Unique
    private void bbspp$readTextureDirect(GlTexture texture, int x, int y, int radius, int handleMax)
    {
        int realWidth = texture.getWidth(0);
        int realHeight = texture.getHeight(0);

        if (realWidth <= 0 || realHeight <= 0)
        {
            return;
        }

        try
        {
            // Window resizing can temporarily leave logical and texture sizes out of sync.
            long cx = x;
            long cy = y;

            if (this.gpuWidth > 0 && this.gpuHeight > 0)
            {
                cx = x * (long) realWidth / this.gpuWidth;
                cy = y * (long) realHeight / this.gpuHeight;
            }

            cx = Math.max(0L, Math.min(cx, realWidth - 1L));
            cy = Math.max(0L, Math.min(cy, realHeight - 1L));

            long r = Math.min(radius, Math.max(realWidth, realHeight));

            int x0 = (int) Math.max(0L, cx - r);
            int y0 = (int) Math.max(0L, cy - r);
            int x1 = (int) Math.min(realWidth - 1L, cx + r);
            int y1 = (int) Math.min(realHeight - 1L, cy + r);
            int w = x1 - x0 + 1;
            int h = y1 - y0 + 1;

            if (w <= 0 || h <= 0)
            {
                return;
            }

            int needed = w * h * 4;

            if (bbspp$directBuffer == null || bbspp$directBuffer.capacity() < needed)
            {
                bbspp$directBuffer = BufferUtils.createFloatBuffer(needed);
            }

            FloatBuffer fb = bbspp$directBuffer;
            fb.clear();

            // Other texture downloads can leave a row stride larger than this read window.
            try (PixelPackState ignored = PixelPackState.push())
            {
                GL45.glGetTextureSubImage(texture.getGlId(), 0, x0, y0, 0, w, h, 1, GL11.GL_RGBA, GL11.GL_FLOAT, fb);
            }

            int centerId = 0;
            int nearestHandle = 0;
            long nearestDist = Long.MAX_VALUE;
            long radiusSq = (long) radius * radius;
            int icx = (int) cx;
            int icy = (int) cy;

            for (int py = 0; py < h; py++)
            {
                for (int px = 0; px < w; px++)
                {
                    int base = (py * w + px) * 4;

                    if ((int) (fb.get(base + 3) * 255F) < 1)
                    {
                        continue;
                    }

                    int id = (int) (fb.get(base) * 255F)
                        | ((int) (fb.get(base + 1) * 255F) << 8)
                        | ((int) (fb.get(base + 2) * 255F) << 16);
                    int fx = x0 + px;
                    int fy = y0 + py;

                    if (fx == icx && fy == icy)
                    {
                        centerId = id;
                    }

                    if (id >= 1 && id <= handleMax)
                    {
                        long dx = fx - icx;
                        long dy = fy - icy;
                        long dist = dx * dx + dy * dy;

                        if (dist <= radiusSq && dist < nearestDist)
                        {
                            nearestDist = dist;
                            nearestHandle = id;
                        }
                    }
                }
            }

            int resolved = nearestHandle != 0 ? nearestHandle : centerId;

            if (resolved != 0)
            {
                this.index = resolved;
            }
        }
        catch (Throwable t)
        {
            if (!bbspp$loggedDirectError)
            {
                bbspp$loggedDirectError = true;
                BBSPlusPlusMod.LOGGER.warn("[BBS++] 拾取纹理直读不可用（{}）", t.getClass().getSimpleName());
            }
        }
    }
}
