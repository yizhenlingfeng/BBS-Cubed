package gbeic.bbsplusplus.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import gbeic.bbsplusplus.mixin.GameRendererAccessor;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

final class ItemSprayCameraAdapter
{
    private ItemSprayCameraAdapter() {}

    static Matrix4f getCameraRelativeModelMatrix(FormRenderingContext context)
    {
        return getWorldViewInverseMatrix(context).mul(context.stack.peek().getPositionMatrix());
    }

    private static Matrix4f getWorldViewInverseMatrix(FormRenderingContext context)
    {
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();

        if (camera == null)
        {
            return new Matrix4f(RenderSystem.getInverseViewRotationMatrix());
        }

        Matrix4f matrix = new Matrix4f()
            .rotate(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()))
            .rotate(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180F));

        if (shouldStripIrisViewBobbing())
        {
            // Iris moves view bobbing from the projection into the model-view matrix.
            Matrix4f bobbing = createViewBobbingMatrix(context.getTransition());

            bobbing.mul(matrix);
            matrix = bobbing;
        }

        return matrix.invert();
    }

    private static boolean shouldStripIrisViewBobbing()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        return BBSRendering.isIrisShadersEnabled()
            && client != null
            && client.options != null
            && Boolean.TRUE.equals(client.options.getBobView().getValue());
    }

    private static Matrix4f createViewBobbingMatrix(float tickDelta)
    {
        MatrixStack stack = new MatrixStack();
        MinecraftClient client = MinecraftClient.getInstance();

        try
        {
            ((GameRendererAccessor) client.gameRenderer).bbspp$invokeBobView(stack, tickDelta);
        }
        catch (Throwable ignored)
        {
            return new Matrix4f();
        }

        return new Matrix4f(stack.peek().getPositionMatrix());
    }
}
