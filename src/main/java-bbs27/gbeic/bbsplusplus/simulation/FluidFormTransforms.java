package gbeic.bbsplusplus.simulation;

import mchorse.bbs_mod.film.FilmMatrices;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import org.joml.Matrix4f;

import java.util.Map;

public final class FluidFormTransforms
{
    private FluidFormTransforms()
    {}

    public static Matrix4f worldMatrix(Map<String, IEntity> entities, IEntity entity, float transition)
    {
        Matrix4f base = FilmMatrices.getMatrixForRenderWithRotation(entity, 0, 0, 0, transition);
        var result = FilmMatrices.getTotalMatrix(entities, entity.getForm().anchor.get(), base, 0, 0, 0, transition, 0);

        return result == null || result.a == null ? base : result.a;
    }

    public static float previewScale(Form form)
    {
        return form.uiScale.get();
    }
}
