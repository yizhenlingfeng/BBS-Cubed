package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.BBSPlusPlusMod;
import gbeic.bbsplusplus.mixin.DataManagerAccessor;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.ModelConstraintsManager;
import mchorse.bbs_mod.utils.pose.ModelIKManager;
import mchorse.bbs_mod.utils.pose.ModelPhysicsManager;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.presets.DataManager;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class AutoSavePresetState
{
    private static final long DELAY_NANOS = TimeUnit.MILLISECONDS.toNanos(500);

    public enum Kind
    {
        IK(ModelIKManager.INSTANCE),
        PHYSICS(ModelPhysicsManager.INSTANCE),
        CONSTRAINTS(ModelConstraintsManager.INSTANCE),
        POSE(PoseManager.INSTANCE),
        RIG(RigPresetManager.manager());

        public final DataManager manager;

        Kind(DataManager manager)
        {
            this.manager = manager;
        }
    }

    public enum Status
    {
        ACTIVE, QUEUED, WRITING, FAILED
    }

    public static final class Scope
    {
        private final String group;
        private final Map<Kind, Target> targets = new EnumMap<>(Kind.class);

        private Scope(String group)
        {
            this.group = group;
        }
    }

    private record ScopeKey(String part, String model, String group)
    {}

    private static final class Target
    {
        private final Scope scope;
        private final Kind kind;
        private final String name;
        private boolean failed;

        private Target(Scope scope, Kind kind, String name)
        {
            this.scope = scope;
            this.kind = kind;
            this.name = name;
        }
    }

    @FunctionalInterface
    public interface SnapshotSource
    {
        Supplier<MapType> capture();
    }

    private record Pending(SnapshotSource snapshot, long due, ModelRevision source)
    {}

    private static final class ModelRevision
    {
        private long revision;
    }

    /* Scope values do not retain their block or form. A closed world can release its bindings. */
    private static final Map<Object, Map<ScopeKey, Scope>> scopes = new WeakHashMap<>();
    private static final Map<ModelForm, ModelRevision> revisions = new WeakHashMap<>();
    private static final Map<Target, Pending> pending = new LinkedHashMap<>();
    private static WriteJob writing;

    private static final class WriteJob
    {
        final Target target;
        final MapType cache;
        final BaseType cachedGroup;
        final PresetFileWriter.Write write = new PresetFileWriter.Write();

        WriteJob(Target target)
        {
            this.target = target;
            this.cache = ((DataManagerAccessor) target.kind.manager).bbspp$getData();
            this.cachedGroup = this.cache.get(target.scope.group);
        }
    }

    private AutoSavePresetState()
    {}

    public static Kind kindOf(DataManager manager)
    {
        for (Kind kind : Kind.values())
        {
            if (manager != null && kind.manager == manager)
            {
                return kind;
            }
        }

        return null;
    }

    public static Scope scope(UIElement source, Form form, Pose standalonePose, String group)
    {
        return resolveScope(source, form, standalonePose, group, true);
    }

    public static Scope existingScope(UIElement source, Form form, Pose standalonePose, String group)
    {
        return scopes.isEmpty() ? null : resolveScope(source, form, standalonePose, group, false);
    }

    private static Scope resolveScope(UIElement source, Form form, Pose standalonePose, String group, boolean create)
    {
        if (group == null || group.isEmpty())
        {
            return null;
        }

        UIModelBlockPanel panel = source.getAncestor(UIModelBlockPanel.class);
        Object owner = form == null ? standalonePose : form;
        String part = "";
        if (panel != null)
        {
            var block = panel.getModelBlock();
            if (block == null || form == null || block.getProperties().getForm() != FormUtils.getRoot(form))
            {
                return null;
            }

            owner = block;
            if (form.getParent() != null)
            {
                part = FormUtils.getPath(form);
            }
        }
        if (owner == null)
        {
            return null;
        }

        String modelId = form instanceof ModelForm modelForm ? modelForm.model.get() : "";
        ScopeKey key = new ScopeKey(part, modelId, group);

        if (create)
        {
            return scopes.computeIfAbsent(owner, ignored -> new LinkedHashMap<>())
                .computeIfAbsent(key, ignored -> new Scope(group));
        }

        Map<ScopeKey, Scope> ownerScopes = scopes.get(owner);
        return ownerScopes == null ? null : ownerScopes.get(key);
    }

    public static String targetName(Scope scope, Kind kind)
    {
        Target target = scope == null ? null : scope.targets.get(kind);

        return target == null ? null : target.name;
    }

    public static boolean canBind(Scope scope, Kind kind, String name)
    {
        return scope != null && kind.manager != null && name != null && !name.isEmpty()
            && RigPresetManager.canBind(kind.manager, scope.group, name);
    }

    public static void bind(Scope scope, Kind kind, String name)
    {
        if (!canBind(scope, kind, name) || name.equals(targetName(scope, kind)))
        {
            return;
        }

        unbind(scope, kind);
        scope.targets.put(kind, new Target(scope, kind, name));
    }

    public static void unbind(Scope scope, Kind kind)
    {
        Target target = scope.targets.remove(kind);
        if (target != null)
        {
            pending.remove(target);
        }
    }

    public static Status status(Scope scope, Kind kind, String name)
    {
        Target target = scope == null ? null : scope.targets.get(kind);
        if (target == null || !target.name.equals(name))
        {
            return null;
        }
        if (writing != null && writing.target == target)
        {
            return Status.WRITING;
        }
        if (pending.containsKey(target))
        {
            return Status.QUEUED;
        }

        return target.failed ? Status.FAILED : Status.ACTIVE;
    }

    public static void scheduleModel(UIElement source, Kind kind, String group, ModelForm form)
    {
        if (form == null || scopes.isEmpty())
        {
            return;
        }

        Scope scope = existingScope(source, form, null, group);
        schedule(scope, kind, form, () -> ModelPresetSnapshot.capture(kind, form));
    }

    public static void schedulePose(UIElement source, String group, Form form, Pose pose)
    {
        if (pose != null)
        {
            Scope scope = existingScope(source, form, pose, group);
            schedule(scope, Kind.POSE, form, () -> ModelPresetSnapshot.capture(pose));
        }
    }

    public static void schedule(Scope scope, Kind kind, Form form, SnapshotSource snapshot)
    {
        Target target = scope == null ? null : scope.targets.get(kind);
        if (target == null)
        {
            return;
        }

        ModelRevision source = null;
        if (form instanceof ModelForm modelForm)
        {
            var model = modelForm.model;
            ModelRevision revision = revisions.computeIfAbsent(modelForm, ignored ->
            {
                ModelRevision tracker = new ModelRevision();
                model.preCallback((value, flag) -> freezePending(tracker));
                model.postCallback((value, flag) -> tracker.revision++);
                return tracker;
            });
            long scheduledRevision = revision.revision;
            String modelId = model.get();
            SnapshotSource capture = snapshot;
            snapshot = () -> revision.revision == scheduledRevision && Objects.equals(modelId, model.get())
                ? capture.capture() : null;
            source = revision;
        }

        pending.put(target, new Pending(snapshot, System.nanoTime() + DELAY_NANOS, source));
    }

    private static void freezePending(ModelRevision source)
    {
        /* The BBS model picker reuses the form object. Capture its queued edits before the model id changes. */
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext())
        {
            var entry = iterator.next();
            Pending save = entry.getValue();
            if (save.source == source)
            {
                try
                {
                    Supplier<MapType> data = save.snapshot.capture();
                    entry.setValue(new Pending(() -> data, save.due, null));
                }
                catch (Exception e)
                {
                    entry.getKey().failed = true;
                    iterator.remove();
                    BBSPlusPlusMod.LOGGER.warn("Could not capture pending preset before switching models", e);
                }
            }
        }
    }

    public static void tick(MinecraftClient client)
    {
        if (writing != null || pending.isEmpty())
        {
            return;
        }

        long now = System.nanoTime();
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext() && writing == null)
        {
            var entry = iterator.next();
            Target target = entry.getKey();
            Pending save = entry.getValue();
            if (now >= save.due)
            {
                iterator.remove();
                save(client, target, save);
            }
        }
    }

    private static void save(MinecraftClient client, Target target, Pending save)
    {
        try
        {
            Supplier<MapType> data = save.snapshot.capture();
            if (data == null)
            {
                return;
            }

            Link link = ((DataManagerAccessor) target.kind.manager).bbspp$getFile(target.scope.group);
            var file = BBSMod.getProvider().getFile(link);
            if (file == null)
            {
                target.failed = true;
                return;
            }

            Path path = file.toPath().toAbsolutePath().normalize();
            WriteJob job = new WriteJob(target);
            writing = job;
            PresetFileWriter.submit(client, job.write, path, link, target.name, data, group -> finish(job, group));
        }
        catch (Exception e)
        {
            writing = null;
            target.failed = true;
            BBSPlusPlusMod.LOGGER.warn("Could not prepare auto-save for preset {}", target.name, e);
        }
    }

    public static void beforeManualWrite(DataManager manager, String group, String... names)
    {
        for (String name : names)
        {
            pending.keySet().removeIf(target -> target.kind.manager == manager
                && target.scope.group.equals(group) && target.name.equals(name));
        }

        WriteJob job = writing;
        if (job == null || job.target.kind.manager != manager || !job.target.scope.group.equals(group))
        {
            return;
        }

        MapType committed = job.write.cancel();
        if (committed != null)
        {
            publish(job, committed);
        }
    }

    private static void finish(WriteJob job, MapType group)
    {
        writing = null;
        if (job.write.isCancelled())
        {
            return;
        }

        Target target = job.target;
        target.failed = group == null;
        publish(job, group);
        if (group != null && !group.has(target.name) && target.scope.targets.get(target.kind) == target)
        {
            unbind(target.scope, target.kind);
        }
    }

    private static void publish(WriteJob job, MapType group)
    {
        Target target = job.target;
        String name = target.scope.group;
        MapType currentCache = ((DataManagerAccessor) target.kind.manager).bbspp$getData();
        if (currentCache != job.cache || currentCache.get(name) != job.cachedGroup)
        {
            return;
        }

        if (group == null)
        {
            currentCache.remove(name);
        }
        else
        {
            currentCache.put(name, group);
        }
        RigPresetManager.invalidateList(target.kind.manager, name);
    }
}
