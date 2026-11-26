package gbeic.bbsplusplus.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gbeic.bbsplusplus.client.renderer.DeferredModelDraw;
import gbeic.bbsplusplus.client.renderer.ModelUVTransformRuntime;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import org.joml.Matrix3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Supplier;

@Mixin(value = {FormTranslucentQueue.ModelVAOCommand.class, FormTranslucentQueue.BOBJCommand.class,
    FormTranslucentQueue.VertexBufferCommand.class}, remap = false)
public abstract class DeferredModelDrawMixin implements DeferredModelDraw
{
    @Unique private ShaderProgram bbspp$shader;
    @Unique private ModelUVTransformRuntime.Transform bbspp$uv;
    @Unique private List<Uniform> bbspp$grade;
    @Unique private boolean bbspp$cpu;

    @Override
    public void bbspp$setDrawState(ShaderProgram shader, ModelUVTransformRuntime.Transform uv, boolean cpu)
    {
        this.bbspp$shader = shader;
        this.bbspp$uv = uv;
        this.bbspp$cpu = cpu;

        GlUniform tint = shader.getUniform("TextureTint");
        if (tint != null)
        {
            this.bbspp$grade = List.of(
                Uniform.capture(tint, 4),
                Uniform.capture(shader.getUniform("TextureWhiten"), 1),
                Uniform.capture(shader.getUniform("GlintStrength"), 1),
                Uniform.capture(shader.getUniform("GlintBrightness"), 1),
                Uniform.capture(shader.getUniform("GlintPhase"), 1),
                Uniform.capture(shader.getUniform("GlintColor"), 4));
        }
    }

    @WrapMethod(method = "draw")
    private void bbspp$restoreUv(Operation<Void> draw)
    {
        if (this.bbspp$uv == null || this.bbspp$cpu)
        {
            draw.call();
        }
        else
        {
            ModelUVTransformRuntime.withTransform(this.bbspp$uv, () -> draw.call());
        }
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"))
    private Object bbspp$restoreShader(Supplier<?> source, Operation<Object> original)
    {
        if (this.bbspp$shader == null)
        {
            return original.call(source);
        }

        if (this.bbspp$grade != null)
        {
            this.bbspp$grade.forEach(Uniform::restore);
        }
        if (this.bbspp$cpu)
        {
            ModelUVTransformRuntime.clearShader(this.bbspp$shader);
            GlUniform normal = this.bbspp$shader.getUniform("NormalMat");
            if (normal != null) normal.set(new Matrix3f());
        }

        return this.bbspp$shader;
    }
}
