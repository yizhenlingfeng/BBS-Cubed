package gbeic.bbsplusplus.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gbeic.bbsplusplus.api.BonePbrHolder;
import gbeic.bbsplusplus.api.GlintHolder;
import gbeic.bbsplusplus.api.GlintSettingsHolder;
import gbeic.bbsplusplus.api.GroupGlintHolder;
import gbeic.bbsplusplus.api.GroupPbrHolder;
import gbeic.bbsplusplus.api.GroupTextureHolder;
import gbeic.bbsplusplus.client.glint.GlintRenderer;
import gbeic.bbsplusplus.client.renderer.DeferredModelDraw;
import gbeic.bbsplusplus.client.screen.ModelTextureGradeShader;
import mchorse.bbs_mod.forms.FormTranslucentQueue;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicVAORenderer;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.FormPbr;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisUtils;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.function.Function;

/**
 * 在材质绘制阶段解析骨骼纹理和 PBR 覆盖。
 *
 * <p>FS 的渲染架构按<b>材质名</b>解析纹理（{@code textureResolver.apply(material)}，
 * 每 group 按材质分 VAO 逐一绑定绘制），与 CML 的"每 group 单 VAO + textureOverride
 * 字段"不同。故接线点选在 renderGroup 内<b>唯一一处</b> {@code Function.apply} 调用：
 * 若当前 {@link ModelGroup} 带有骨骼纹理覆盖（{@link GroupTextureHolder}，每帧由
 * ModelMixin 从 Pose 填充），则整组所有材质一律解析为该覆盖纹理 —— 语义与 CML 的
 * "选中骨骼整体换肤"一致；否则回落原 resolver（动画轨道 > 编辑器静态材质 > 模型默认）。</p>
 *
 * <p>局限：resolver 为 null 的调用方（不经 ModelFormRenderer 的裸渲染）不会触发绑定，
 * 覆盖同样不生效 —— 与原版行为一致，主场景（form 渲染）恒传 resolver。</p>
 */
@Mixin(value = CubicVAORenderer.class, remap = false)
public abstract class CubicVAORendererMixin
{
    @Shadow(remap = false)
    private ShaderProgram program;

    @Shadow(remap = false)
    private mchorse.bbs_mod.cubic.ModelInstance model;

    @Shadow(remap = false)
    private boolean bakePass;

    @Shadow(remap = false)
    private Set<ModelGroup> cpuGroups;

    @Inject(method = "renderGroup", at = @At("HEAD"), require = 1, remap = false)
    private void bbspp_cml$applyGroupGlint(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model, CallbackInfoReturnable<Boolean> cir)
    {
        /* 附魔光效：优先使用 Model.applyPose() 传播的 group 级光效；
         * 若未激活（动画器绕过 applyPose 直接设 group.current），
         * 回退到 Transform 上的渲染期光效。 */
        boolean glint = group != null && ((GroupGlintHolder) group).bbspp_cml$getGlint();
        Color glintColor = group != null ? ((GroupGlintHolder) group).bbspp_cml$getGlintColor() : null;
        float glintSpeed = 1F;
        float glintBrightness = 1F;

        if (group != null)
        {
            GlintSettingsHolder tuning = (GlintSettingsHolder) group;

            glintSpeed = tuning.bbspp_cml$getGlintSpeed();
            glintBrightness = tuning.bbspp_cml$getGlintBrightness();
        }

        if (!glint && group != null && group.current instanceof GlintHolder renderGlint)
        {
            glint = renderGlint.bbspp_cml$getGlint();
            glintColor = renderGlint.bbspp_cml$getGlintColor();

            if (group.current instanceof GlintSettingsHolder renderTuning)
            {
                glintSpeed = renderTuning.bbspp_cml$getGlintSpeed();
                glintBrightness = renderTuning.bbspp_cml$getGlintBrightness();
            }
        }

        /* 必须逐组写入（含关闭时的 0）—— 否则同一模型里前一个开了光效的骨骼
         * 会把状态泄漏给后一个。仅限 VAO 渲染；CPU 路径靠 select() 的整模型 fallback。 */
        if (ModelTextureGradeShader.isGlintPerGroup())
        {
            ModelTextureGradeShader.applyGlint(this.program, glint, glintColor, glintSpeed, glintBrightness);
        }
    }

    /**
     * Iris 光影下的附魔光效第二遍：在同一 group 的材质绘制全部结束后，用原版 glint 程序
     * 把该组的 VAO 再画一遍，交给光影包的 {@code gbuffers_armor_glint} 输出。
     *
     * <p>不能放在 HEAD：glint 用 {@code depthFunc(EQUAL)}，必须等基础几何写完深度后才有效；
     * 也不能用 {@code cir.getReturnValue()} 判断是否画过——正常 VAO 路径返回值恒为 false。</p>
     */
    @Inject(method = "renderGroup", at = @At("RETURN"), require = 1, remap = false)
    private void bbspp_cml$renderIrisGlint(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model, CallbackInfoReturnable<Boolean> cir)
    {
        /* 混合模式的 CPU 烘焙 pass 不写屏幕，不能在这里追加光效。 */
        if (this.bakePass || !group.isVisible())
        {
            return;
        }

        /* 混合模式的 CPU 组由 super.renderGroup() 用 BufferBuilder 绘制，基础深度不在
         * 本 pass 的 VAO 里，跳过。不能调用 isCpuGroup：该方法在编译期 BBS jar 里不存在。 */
        if (this.cpuGroups != null && this.cpuGroups.contains(group))
        {
            return;
        }

        if (GlintRenderer.shouldRender(this.program, group))
        {
            GlintRenderer.render(this.model, group, stack);
        }
    }

    @WrapOperation(method = "drawMaterial", at = @At(value = "INVOKE",
        target = "Lmchorse/bbs_mod/forms/FormTranslucentQueue;add(Lmchorse/bbs_mod/forms/FormTranslucentQueue$DrawCommand;)V"))
    private void bbspp$captureMaterialDraw(FormTranslucentQueue.DrawCommand command, Operation<Void> enqueue)
    {
        enqueue.call(DeferredModelDraw.capture(command, this.program, false));
    }

    @Redirect(
        method = "drawMaterial",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;",
            remap = false
        ),
        remap = false
    )
    private Object bbspp_cml$resolveBoneTexture(Function<String, Link> resolver, Object material, MatrixStack stack, ModelGroup group)
    {
        Link override = ((GroupTextureHolder) group).bbspp_cml$getTextureOverride();

        if (override != null)
        {
            return override;
        }

        return resolver.apply((String) material);
    }

    /**
     * 逐骨骼 PBR 覆盖：当当前 group 带有骨骼级 PBR 值（任一 > 0）时，
     * 用骨骼的五值构造独立的 albedo variant key 并 track，使 Iris 的 PBR
     * 按骨骼值生成 specular/normal 贴图，覆盖材质级 PBR。
     *
     * <p>原生 {@code FormPbr.resolveAlbedo} 按 form identity + material name
     * 构造 variant key；这里在 group 有 PBR 覆盖时追加骨骼五值的量化片段，
     * 确保不同 PBR 值的骨骼拿到不同 GL texture id（Iris 按 id 缓存 PBR holder）。</p>
     */
    @Redirect(
        method = "drawMaterial",
        at = @At(
            value = "INVOKE",
            target = "Lmchorse/bbs_mod/forms/renderers/utils/FormPbr;resolveAlbedo(Lmchorse/bbs_mod/forms/forms/ModelForm;Ljava/lang/String;Lmchorse/bbs_mod/resources/Link;Lmchorse/bbs_mod/graphics/texture/Texture;)Lmchorse/bbs_mod/graphics/texture/Texture;",
            remap = false
        ),
        require = 1,
        remap = false
    )
    private Texture bbspp_cml$resolveBonePbrAlbedo(ModelForm form, String material, Link link, Texture texture, MatrixStack stack, ModelGroup group)
    {
        /* 先走原生逻辑（材质级 PBR）。 */
        Texture base = FormPbr.resolveAlbedo(form, material, link, texture);

        /* 逐骨骼 PBR 覆盖：仅在 Iris 启用、link 有效时介入。 */
        if (form == null || link == null || !BBSRendering.isIrisShadersEnabled())
        {
            return base;
        }

        /* 优先使用 Model.applyPose() 传播的 group 级 PBR；
         * 若未激活（动画器绕过 applyPose 直接设 group.current），
         * 回退到 Transform 上的渲染期 PBR（与 glint 的 fallback 同构）。 */
        GroupPbrHolder pbr = (GroupPbrHolder) group;
        float smooth = pbr.bbspp_cml$getSmoothness();
        float metal = pbr.bbspp_cml$getMetallic();
        float sss = pbr.bbspp_cml$getSss();
        float emission = pbr.bbspp_cml$getEmission();
        float relief = pbr.bbspp_cml$getRelief();

        if (smooth <= 0F && metal <= 0F && sss <= 0F && emission <= 0F && relief <= 0F
            && group.current instanceof BonePbrHolder renderPbr)
        {
            smooth = renderPbr.bbspp_cml$getSmoothness();
            metal = renderPbr.bbspp_cml$getMetallic();
            sss = renderPbr.bbspp_cml$getSss();
            emission = renderPbr.bbspp_cml$getEmission();
            relief = renderPbr.bbspp_cml$getRelief();
        }

        if (smooth <= 0F && metal <= 0F && sss <= 0F && emission <= 0F && relief <= 0F)
        {
            return base;
        }

        /* 构造骨骼级 variant key：追加五值的量化片段，确保每个唯一 PBR 组合拿到独立 GL id。 */
        String materialKey = material == null ? "" : material;
        String boneKey = "pbr_bone:" + materialKey + ":" + System.identityHashCode(form)
            + ":" + Math.round(smooth * 255F)
            + ":" + Math.round(metal * 255F)
            + ":" + Math.round(sss * 255F)
            + ":" + Math.round(emission * 255F)
            + ":" + Math.round(relief * 255F);

        if (BBSModClient.getTextures() == null)
        {
            return base;
        }

        Texture variant = BBSModClient.getTextures().getVariant(link, boneKey);

        if (variant == null || variant == BBSModClient.getTextures().getError())
        {
            return base;
        }

        IrisUtils.trackPbrVariant(variant, link, smooth, metal, sss, emission, relief);

        return variant;
    }
}
