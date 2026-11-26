package gbeic.bbsplusplus.client.ui.presets;

import gbeic.bbsplusplus.mixin.DataManagerAccessor;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.ModelConstraintsManager;
import mchorse.bbs_mod.utils.pose.ModelIKManager;
import mchorse.bbs_mod.utils.pose.ModelPhysicsManager;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.presets.DataManager;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public final class ModelPresetReload
{
    private static final List<DataManager> MANAGERS = Stream.of(
        ModelIKManager.INSTANCE, ModelPhysicsManager.INSTANCE, ModelConstraintsManager.INSTANCE,
        PoseManager.INSTANCE, RigPresetManager.manager()
    ).filter(Objects::nonNull).toList();

    private ModelPresetReload()
    {}

    public static boolean handles(DataManager manager)
    {
        return manager != null && MANAGERS.contains(manager);
    }

    public static void clear()
    {
        MANAGERS.forEach(DataManager::clear);
    }

    public static void onAssetChanged(Path path, WatchDogEvent event)
    {
        DataManager manager = managerFor(path.getFileName().toString());
        boolean folderMayHaveChanged = manager == null && (event == WatchDogEvent.DELETED
            || (event == WatchDogEvent.CREATED && Files.isDirectory(path)));

        if (manager == null && !folderMayHaveChanged)
        {
            return;
        }

        Link link = BBSMod.getProvider().getLink(path.toFile());
        if (link == null || !Link.isAssets(link))
        {
            return;
        }

        String prefix = ModelManager.MODELS_PREFIX;
        if (link.path.equals(prefix.substring(0, prefix.length() - 1)) && folderMayHaveChanged)
        {
            clear();
        }
        else if (link.path.startsWith(prefix))
        {
            String relative = link.path.substring(prefix.length());
            int parentEnd = relative.lastIndexOf('/');

            if (manager != null && parentEnd > 0)
            {
                String group = relative.substring(0, parentEnd);
                PresetFileWriter.onFileChanged(path,
                    () ->
                    {
                        ((DataManagerAccessor) manager).bbspp$getData().remove(group);
                        RigPresetManager.invalidateList(manager, group);
                    });
            }
            else if (folderMayHaveChanged)
            {
                /* The watcher can report a replaced folder without emitting events for its contents. */
                for (DataManager cachedManager : MANAGERS)
                {
                    var groups = ((DataManagerAccessor) cachedManager).bbspp$getData().keys();
                    for (String group : List.copyOf(groups))
                    {
                        if (group.equals(relative) || group.startsWith(relative + "/"))
                        {
                            groups.remove(group);
                            RigPresetManager.invalidateList(cachedManager, group);
                        }
                    }
                }
            }
        }
    }

    public static boolean isPresetEvent(Path path)
    {
        String name = path.getFileName().toString();
        if (name.endsWith(".tmp"))
        {
            name = name.substring(0, name.length() - ".tmp".length());
        }
        if (name.endsWith(PresetFileWriter.STAGED_SUFFIX))
        {
            name = name.substring(0, name.length() - PresetFileWriter.STAGED_SUFFIX.length());
        }

        return managerFor(name) != null && path.toAbsolutePath().normalize().startsWith(
            BBSMod.getAssetsFolder().toPath().toAbsolutePath().normalize().resolve(ModelManager.MODELS_PREFIX));
    }

    public static void onPresetEvent(Path path, WatchDogEvent event)
    {
        if (managerFor(path.getFileName().toString()) != null)
        {
            onAssetChanged(path, event);
        }
    }

    private static DataManager managerFor(String fileName)
    {
        return switch (fileName)
        {
            case "ik_presets.json" -> ModelIKManager.INSTANCE;
            case "physics_presets.json" -> ModelPhysicsManager.INSTANCE;
            case "constraints_presets.json" -> ModelConstraintsManager.INSTANCE;
            case "poses.json" -> PoseManager.INSTANCE;
            case "rig.json" -> RigPresetManager.manager();
            default -> null;
        };
    }
}
