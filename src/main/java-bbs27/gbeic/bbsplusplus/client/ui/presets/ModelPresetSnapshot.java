package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.client.ui.presets.AutoSavePresetState.Kind;
import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraintsIO;
import mchorse.bbs_mod.cubic.ik.BoneIKIO;
import mchorse.bbs_mod.cubic.ik.IKControl;
import mchorse.bbs_mod.cubic.ik.JointDoF;
import mchorse.bbs_mod.cubic.physics.BonePhysicsIO;
import mchorse.bbs_mod.cubic.physics.PhysicsControl;
import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.forms.forms.utils.ValueBones;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueWindControl;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Copies just the live fields used by the preset format. BBS's codecs run on the detached values. */
final class ModelPresetSnapshot
{
    private interface BoneValues
    {
        String id();

        void restore(FormBone bone);
    }

    private record Constraints(String id, BoneConstraint constraint) implements BoneValues
    {
        @Override
        public void restore(FormBone bone)
        {
            bone.constraints.setRuntimeValue(this.constraint);
        }
    }

    private record IK(String id, String target, String poleTarget, int length, boolean tipRotation,
        boolean stretch, boolean squash, boolean classic, IKControl control, JointDoF joint) implements BoneValues
    {
        IK(FormBone bone)
        {
            this(bone.getId(), bone.ikTarget.get(), bone.ikPoleTarget.get(), bone.ikChainLength.get(),
                bone.ikTipRotation.get(), bone.ikStretch.get(), bone.ikSquash.get(), bone.ikClassic.get(),
                bone.ik.get().copy(), bone.joint.get().copy());
        }

        @Override
        public void restore(FormBone bone)
        {
            bone.ikTarget.setRuntimeValue(this.target);
            bone.ikPoleTarget.setRuntimeValue(this.poleTarget);
            bone.ikChainLength.setRuntimeValue(this.length);
            bone.ikTipRotation.setRuntimeValue(this.tipRotation);
            bone.ikStretch.setRuntimeValue(this.stretch);
            bone.ikSquash.setRuntimeValue(this.squash);
            bone.ikClassic.setRuntimeValue(this.classic);
            bone.ik.setRuntimeValue(this.control);
            bone.joint.setRuntimeValue(this.joint);
        }
    }

    private record Physics(String id, String end, String target, int iterations, boolean collisions, float radius,
        boolean relativeGravity, float gravityX, float gravityY, float gravityZ, PhysicsControl control) implements BoneValues
    {
        Physics(FormBone bone)
        {
            this(bone.getId(), bone.physicsEnd.get(), bone.physicsTargetBone.get(), bone.physicsIterations.get(),
                bone.physicsCollisions.get(), bone.physicsRadius.get(), bone.physicsRelativeGravity.get(),
                bone.physicsGravityRotateX.get(), bone.physicsGravityRotateY.get(), bone.physicsGravityRotateZ.get(),
                bone.physics.get().copy());
        }

        @Override
        public void restore(FormBone bone)
        {
            bone.physicsEnd.setRuntimeValue(this.end);
            bone.physicsTargetBone.setRuntimeValue(this.target);
            bone.physicsIterations.setRuntimeValue(this.iterations);
            bone.physicsCollisions.setRuntimeValue(this.collisions);
            bone.physicsRadius.setRuntimeValue(this.radius);
            bone.physicsRelativeGravity.setRuntimeValue(this.relativeGravity);
            bone.physicsGravityRotateX.setRuntimeValue(this.gravityX);
            bone.physicsGravityRotateY.setRuntimeValue(this.gravityY);
            bone.physicsGravityRotateZ.setRuntimeValue(this.gravityZ);
            bone.physics.setRuntimeValue(this.control);
        }
    }

    static Supplier<MapType> capture(Kind kind, ModelForm form)
    {
        List<BoneValues> values = new ArrayList<>();
        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone bone) || bone.getId().isEmpty())
            {
                continue;
            }

            BoneValues capture = switch (kind)
            {
                case CONSTRAINTS -> bone.constraints.get().isActive()
                    ? new Constraints(bone.getId(), bone.constraints.get().copy()) : null;
                case IK -> bone.hasChain() || !bone.joint.get().isFree() ? new IK(bone) : null;
                case PHYSICS -> bone.hasPhysicsChain() ? new Physics(bone) : null;
                case POSE, RIG -> throw new IllegalArgumentException("Pose snapshots come from the pose editor");
            };
            if (capture != null)
            {
                values.add(capture);
            }
        }

        WindControl wind = kind == Kind.PHYSICS ? form.wind.get().copy() : null;
        return () -> encode(kind, values, wind);
    }

    static Supplier<MapType> capture(Pose pose)
    {
        Pose detached = pose.copy();
        if (pose.isEmpty() || !detached.isEmpty())
        {
            return detached::toData;
        }

        /* BBS writes an empty pose map when every stored transform is neutral. */
        return () ->
        {
            MapType data = new MapType();
            data.put("pose", new MapType());
            return data;
        };
    }

    private static MapType encode(Kind kind, List<BoneValues> values, WindControl wind)
    {
        ValueBones bones = new ValueBones("bones");
        for (BoneValues value : values)
        {
            FormBone bone = new FormBone(value.id());
            value.restore(bone);
            bones.add(bone);
        }

        return switch (kind)
        {
            case CONSTRAINTS -> BoneConstraintsIO.write(bones);
            case IK -> BoneIKIO.write(bones);
            case PHYSICS -> BonePhysicsIO.write(bones, new ValueWindControl("wind", wind));
            case POSE, RIG -> throw new IllegalArgumentException("Pose snapshots come from the pose editor");
        };
    }

    private ModelPresetSnapshot()
    {}
}
