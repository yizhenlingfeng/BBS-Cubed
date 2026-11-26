package gbeic.bbsplusplus.client.renderer;

import mchorse.bbs_mod.forms.FormTranslucentQueue;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;

public interface DeferredModelDraw
{
    void bbspp$setDrawState(ShaderProgram shader, ModelUVTransformRuntime.Transform uv, boolean cpu);

    static FormTranslucentQueue.DrawCommand capture(FormTranslucentQueue.DrawCommand command, ShaderProgram shader, boolean cpu)
    {
        ((DeferredModelDraw) command).bbspp$setDrawState(shader, ModelUVTransformRuntime.current(), cpu);
        return command;
    }

    record Uniform(GlUniform target, float[] values)
    {
        public static Uniform capture(GlUniform uniform, int components)
        {
            float[] values = new float[components];
            uniform.getFloatData().get(0, values);
            return new Uniform(uniform, values);
        }

        public void restore()
        {
            this.target.set(this.values);
        }
    }
}
