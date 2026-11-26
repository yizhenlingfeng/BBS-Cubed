package gbeic.bbsplusplus.client.ui.pose;

import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.function.Consumer;

public interface PoseFactoryEdits
{
    void bbspp$apply(String bone, Consumer<PoseTransform> writer);
}
