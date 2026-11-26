package gbeic.bbsplusplus.client;

import gbeic.bbsplusplus.settings.ModSettings;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.WorldFilmController;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.LinkedHashMap;
import java.util.Map;

/** Samples world-film curves before the renderer reads the frame's lighting and weather. */
public final class WorldFilmShaderCurveState
{
    private static final Map<WorldFilmController, CameraClipContext> CONTEXTS = new LinkedHashMap<>();
    private static final CameraClipContext EMPTY = new CameraClipContext();
    private static final Position POSITION = new Position();

    private WorldFilmShaderCurveState()
    {}

    public static void clear()
    {
        CONTEXTS.clear();
    }

    public static void sample(WorldFilmController controller, float transition)
    {
        if (ModSettings.worldFilmShaderCurves == null || !ModSettings.worldFilmShaderCurves.get())
        {
            return;
        }

        CameraClipContext context = new CameraClipContext();
        context.clips = controller.film.camera;
        int tick = Math.max(controller.getTick(), 0);
        context.setup(tick, transition);

        for (Clip clip : context.clips.getClips(tick))
        {
            if (clip instanceof CurveClip)
            {
                context.apply(clip, POSITION);
            }
        }

        CONTEXTS.put(controller, context);
    }

    public static CameraClipContext contextFor(WorldFilmController controller)
    {
        return CONTEXTS.getOrDefault(controller, EMPTY);
    }

    public static Double getValue(String id)
    {
        for (CameraClipContext context : CONTEXTS.values())
        {
            Double value = CurveClip.getValues(context).get(id);

            if (value != null)
            {
                return value;
            }
        }

        return null;
    }
}
