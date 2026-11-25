package gbeic.bbsplusplus.client.renderer;

import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import org.joml.Matrix4f;

final class ItemSprayCameraAdapter
{
    private ItemSprayCameraAdapter() {}

    static Matrix4f getCameraRelativeModelMatrix(FormRenderingContext context)
    {
        // The view rotation (and Iris bobbing) lives in the global model-view.
        // The form stack already contains a camera-relative world transform.
        return new Matrix4f(context.stack.peek().getPositionMatrix());
    }
}
