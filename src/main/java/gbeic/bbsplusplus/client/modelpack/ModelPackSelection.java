package gbeic.bbsplusplus.client.modelpack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class ModelPackSelection
{
    public enum ConflictKind
    {
        EXISTING_MODEL, BUILTIN_MODEL, MISSING_PLUGIN, MISSING_BUILTIN_MODEL, MODEL_KEY, DESTINATION, DESCENDANT;

        boolean reusable()
        {
            return this == EXISTING_MODEL || this == BUILTIN_MODEL;
        }
    }

    public record Conflict(ConflictKind kind, String detail) {}

    public record Commit(List<String> models, List<String> roots, List<ModelPackManifest.Category> categories)
    {
        public Commit
        {
            models = List.copyOf(models);
            roots = List.copyOf(roots);
            categories = List.copyOf(categories);
        }

        public boolean isEmpty()
        {
            return this.models.isEmpty() && this.categories.isEmpty();
        }

        public int members()
        {
            return this.categories.stream().mapToInt(category -> category.members().size()).sum();
        }
    }

    private final ModelPackManifest manifest;
    private final Set<String> modelKeys = new LinkedHashSet<>();
    private final Map<String, Conflict> conflicts;
    private final int selectableModelCount;
    private final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> categories = new LinkedHashSet<>();

    public ModelPackSelection(ModelPackManifest manifest, Map<String, Conflict> directConflicts)
    {
        this.manifest = manifest;
        Map<String, Conflict> conflicts = new LinkedHashMap<>(directConflicts);
        manifest.entries().stream().filter(model -> !model.isBuiltIn())
            .forEach(model -> this.modelKeys.add(model.modelKey()));
        for (String blocked : directConflicts.keySet())
        {
            if (!this.modelKeys.contains(blocked))
            {
                continue;
            }
            for (String parent = ModelPackPaths.parent(blocked); !parent.isEmpty(); parent = ModelPackPaths.parent(parent))
            {
                if (this.modelKeys.contains(parent))
                {
                    conflicts.putIfAbsent(parent, new Conflict(ConflictKind.DESCENDANT, blocked));
                }
            }
        }
        this.conflicts = Collections.unmodifiableMap(conflicts);
        this.selectAll(true);
        this.selectableModelCount = this.selected.size();
        manifest.categories().forEach(category -> this.categories.add(category.sourceId()));
    }

    public Map<String, Conflict> conflicts()
    {
        return this.conflicts;
    }

    public boolean selected(String key)
    {
        return this.selected.contains(key);
    }

    public boolean categorySelected(String sourceId)
    {
        return this.categories.contains(sourceId);
    }

    boolean hasSelectableModels()
    {
        return this.selectableModelCount > 0;
    }

    boolean allModelsSelected()
    {
        return this.selected.size() == this.selectableModelCount && this.hasSelectableModels();
    }

    public void selectAll(boolean value)
    {
        this.selected.clear();
        if (value)
        {
            this.modelKeys.stream().filter(key -> !this.conflicts.containsKey(key)).forEach(this.selected::add);
        }
    }

    public void select(String key, boolean value)
    {
        if (!this.modelKeys.contains(key) || this.conflicts.containsKey(key))
        {
            return;
        }
        if (value)
        {
            this.selected.add(key);
            this.modelKeys.stream().filter(model -> ModelPackPaths.inside(model, key)).forEach(this.selected::add);
        }
        else
        {
            this.selected.remove(key);
            for (String parent = ModelPackPaths.parent(key); !parent.isEmpty(); parent = ModelPackPaths.parent(parent))
            {
                this.selected.remove(parent);
            }
        }
    }

    public void selectCategory(String sourceId, boolean value)
    {
        if (value)
        {
            this.categories.add(sourceId);
        }
        else
        {
            this.categories.remove(sourceId);
        }
    }

    public List<ModelPackManifest.Member> members(ModelPackManifest.Category category)
    {
        if (!this.categorySelected(category.sourceId()))
        {
            return List.of();
        }
        return category.members().stream().filter(member ->
        {
            String key = member.modelKey();
            Conflict conflict = this.conflicts.get(key);
            return this.selected(key) || (conflict != null && conflict.kind().reusable());
        }).toList();
    }

    public Commit freeze()
    {
        List<String> models = this.modelKeys.stream().filter(this.selected::contains).toList();
        List<String> roots = models.stream().filter(key ->
        {
            for (String parent = ModelPackPaths.parent(key); !parent.isEmpty(); parent = ModelPackPaths.parent(parent))
            {
                if (this.selected(parent))
                {
                    return false;
                }
            }
            return true;
        }).toList();
        List<ModelPackManifest.Category> categories = new ArrayList<>();
        for (ModelPackManifest.Category category : this.manifest.categories())
        {
            List<ModelPackManifest.Member> members = this.members(category);
            if (!members.isEmpty())
            {
                categories.add(new ModelPackManifest.Category(category.sourceId(), category.title(), members));
            }
        }
        return new Commit(models, roots, categories);
    }

    public static Map<String, Conflict> conflicts(Path root, Collection<String> modelKeys, Collection<String> visibleKeys)
        throws IOException
    {
        Set<String> exactKeys = Set.copyOf(visibleKeys);
        Map<String, String> visible = visibleKeys.stream().collect(Collectors.toMap(ModelPackPaths::fold, key -> key, (a, b) -> a));
        Map<Path, Map<String, Path>> children = new HashMap<>();
        Map<String, Conflict> conflicts = new LinkedHashMap<>();
        for (String key : modelKeys)
        {
            Path target = ModelPackPaths.resolve(root, key);
            if (exactKeys.contains(key))
            {
                conflicts.put(key, new Conflict(ConflictKind.EXISTING_MODEL, key));
                continue;
            }
            String existing = visible.get(ModelPackPaths.fold(key));
            if (existing != null)
            {
                conflicts.put(key, new Conflict(ConflictKind.MODEL_KEY, existing + " · " + target));
                continue;
            }
            Path blocker = blockingPath(root, target, children);
            if (blocker != null)
            {
                conflicts.put(key, new Conflict(ConflictKind.DESTINATION, blocker.toString()));
            }
        }
        return conflicts;
    }

    private static Path blockingPath(Path root, Path target, Map<Path, Map<String, Path>> cache) throws IOException
    {
        Path directory = root;
        for (Path segment : root.relativize(target))
        {
            Map<String, Path> paths = cache.get(directory);
            if (paths == null)
            {
                paths = new HashMap<>();
                try
                {
                    BasicFileAttributes attributes = Files.readAttributes(directory, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!attributes.isDirectory() || attributes.isOther() || attributes.isSymbolicLink())
                    {
                        return directory;
                    }
                    try (var stream = Files.list(directory))
                    {
                        for (Path child : (Iterable<Path>) stream::iterator)
                        {
                            paths.putIfAbsent(ModelPackPaths.fold(child.getFileName().toString()), child);
                        }
                    }
                }
                catch (NoSuchFileException e)
                {
                    return null;
                }
                cache.put(directory, paths);
            }
            Path next = paths.get(ModelPackPaths.fold(segment.toString()));
            if (next == null)
            {
                return null;
            }
            if (!next.getFileName().toString().equals(segment.toString()) || next.equals(target))
            {
                return next;
            }
            directory = next;
        }
        return null;
    }
}
