package gbeic.bbsplusplus.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gbeic.bbsplusplus.client.morph.MorphRenderContext;
import gbeic.bbsplusplus.client.morph.MorphScreenPicks;
import gbeic.bbsplusplus.client.renderer.DeferredModelDraw;
import gbeic.bbsplusplus.client.renderer.ModelUVTransformRuntime;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.forms.renderers.utils.RenderFrame;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

@Mixin(ModelInstance.class)
public abstract class ModelInstanceMixin
{
    @Shadow public List<String> materials;

    @Redirect(method = "render", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/cubic/ModelInstance;isVAORendered()Z"))
    private boolean bbspp$useCpuUvPath(ModelInstance instance)
    {
        return !(instance.model instanceof Model && this.bbspp$cpuUv()) && instance.isVAORendered();
    }

    @Redirect(method = "collectCpuGroups", at = @At(value = "INVOKE",
        target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object bbspp$includeCpuGroups(Map<?, ?> vaos, Object group)
    {
        return this.bbspp$cpuUv() || MorphRenderContext.current() != null || MorphScreenPicks.isCapturing()
            ? null : vaos.get(group);
    }

    @Redirect(method = "renderHybrid", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/forms/renderers/utils/RenderFrame;isEnabled()Z"))
    private boolean bbspp$cacheStableGeometry()
    {
        return !ModelUVTransformRuntime.current().active() && MorphRenderContext.current() == null
            && !MorphScreenPicks.isCapturing() && RenderFrame.isEnabled();
    }

    @WrapOperation(method = "renderHybrid", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/client/BBSShaders;getModel()Lnet/minecraft/client/gl/ShaderProgram;"))
    private ShaderProgram bbspp$preserveTextureGrade(Operation<ShaderProgram> original,
                                                    @Local(argsOnly = true) ShaderProgram shader)
    {
        return shader.getUniform("TextureTint") != null ? shader : original.call();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/forms/FormTranslucentQueue;add(Lmchorse/bbs_mod/forms/FormTranslucentQueue$DrawCommand;)V"))
    private void bbspp$captureBobjDraw(FormTranslucentQueue.DrawCommand command, Operation<Void> enqueue,
                                      @Local ShaderProgram shader)
    {
        enqueue.call(DeferredModelDraw.capture(command, shader, false));
    }

    @WrapOperation(method = "drawImmediate", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/forms/FormTranslucentQueue;add(Lmchorse/bbs_mod/forms/FormTranslucentQueue$DrawCommand;)V"))
    private void bbspp$captureCpuDraw(FormTranslucentQueue.DrawCommand command, Operation<Void> enqueue,
                                     @Local(argsOnly = true) ShaderProgram shader)
    {
        enqueue.call(DeferredModelDraw.capture(command, shader, true));
    }

    @Inject(method = "drawImmediate", at = @At("HEAD"))
    private void bbspp$prepareCpuShader(BufferBuilder builder, @Coerce Object cached, ShaderProgram shader,
                                        Matrix4f modelView, Matrix3f normalMat, StencilMap stencilMap,
                                        Texture texture, float alpha, CallbackInfo ci)
    {
        ModelUVTransformRuntime.clearShader(shader);
        if (normalMat == null)
        {
            GlUniform normal = shader.getUniform("NormalMat");
            if (normal != null) normal.set(new Matrix3f());
        }
    }

    @Unique
    private boolean bbspp$cpuUv()
    {
        return this.materials.size() <= 1 && ModelUVTransformRuntime.current().active();
    }
}
