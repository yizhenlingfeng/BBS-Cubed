package gbeic.bbsplusplus.client.modelpack;

import gbeic.bbsplusplus.mixin.ModelPackFormCategoriesAccessor;
import gbeic.bbsplusplus.mixin.ModelPackUserSectionAccessor;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.sections.FormSection;
import mchorse.bbs_mod.forms.sections.ModelFormSection;
import mchorse.bbs_mod.forms.sections.UserFormSection;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.*;

public final class ModelPackInstall
{
    private static final int MAX_CATEGORIES = 420;
    private static final long WATCH_WINDOW_NS = 30_000_000_000L;
    private static final Map<Path, Long> publishedPaths = new HashMap<>();

    record Staged(Path folder, Path archive, ArchiveStamp stamp, ModelPackArchive.Inspection inspection,
        ModelPackSelection.Commit selection) implements AutoCloseable
    {
        @Override
        public void close() throws IOException
        {
            deleteTree(this.folder);
        }
    }

    record Preview(Path archive, Path destination, ModelPackArchive.Inspection inspection, ModelPackSelection selection,
        Map<ModelPackManifest.Member, ModelForm> forms) {}

    private record ArchiveStamp(Object fileKey, long size, FileTime created, FileTime modified) {}
    private record CategoryFile(Path file, String id, String title, List<ModelForm> forms, String contents) {}
    private record Published(Path path, BasicFileAttributes identity, boolean tree) {}
    private record ModelIdentity(String category, String key) {}

    private ModelPackInstall()
    {}

    static Path destination()
    {
        return BBSMod.getAssetsPath("models").toPath().toAbsolutePath().normalize();
    }

    static Preview preview(Path archive, ModelPackArchive.Inspection inspection,
        Map<String, ModelPackSelection.Conflict> conflicts) throws IOException
    {
        Map<String, ModelPackSelection.Conflict> statuses = new HashMap<>(conflicts);
        ModelPackSources sources = new ModelPackSources();
        Set<String> unavailable = new HashSet<>();
        for (ModelPackManifest.Model model : inspection.manifest().entries())
        {
            if (model.isBuiltIn())
            {
                var status = sources.builtInStatus(model);
                statuses.put(model.modelKey(), status);
                if (!status.kind().reusable()) unavailable.add(model.modelKey());
            }
        }
        Map<ModelPackManifest.Member, ModelForm> forms = new java.util.IdentityHashMap<>();
        for (ModelPackManifest.Category category : inspection.manifest().categories())
        {
            for (ModelPackManifest.Member member : category.members())
            {
                if (!unavailable.contains(member.modelKey()))
                {
                    forms.put(member, ModelPackForms.read(member));
                }
            }
        }
        return new Preview(archive, destination(), inspection, new ModelPackSelection(inspection.manifest(), statuses), forms);
    }

    static Staged stage(Path archive, ModelPackArchive.Inspection inspection, ModelPackSelection.Commit selection) throws IOException
    {
        ArchiveStamp stamp = archiveStamp(archive);
        Path assets = destination().getParent();
        safeDirectory(assets.getParent());
        Path directory = Files.createTempDirectory(assets.getParent(), ".bbs-model-pack-");
        Staged staged = new Staged(directory, archive, stamp, inspection, selection);
        try
        {
            ModelPackArchive.extract(archive, inspection, selection.roots(), directory);
            checkArchiveStamp(staged);
            return staged;
        }
        catch (IOException | RuntimeException e)
        {
            try
            {
                staged.close();
            }
            catch (IOException cleanup)
            {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
    }

    private static ArchiveStamp archiveStamp(Path archive) throws ModelPackException
    {
        try
        {
            BasicFileAttributes file = attributes(archive);
            if (file.isRegularFile())
            {
                return new ArchiveStamp(file.fileKey(), file.size(), file.creationTime(), file.lastModifiedTime());
            }
        }
        catch (IOException e)
        {
            throw new ModelPackException(ARCHIVE_CHANGED, archive.toString(), e);
        }
        throw new ModelPackException(ARCHIVE_CHANGED, archive.toString());
    }

    private static void checkArchiveStamp(Staged staged) throws ModelPackException
    {
        if (!staged.stamp().equals(archiveStamp(staged.archive())))
        {
            throw new ModelPackException(ARCHIVE_CHANGED, staged.archive().toString());
        }
    }

    /** Called on the client thread. Finish at the queue barrier before the palette or watchdog sees the additions. */
    static void commit(Preview preview, Staged staged) throws IOException
    {
        FormCategories categories = BBSModClient.getFormCategories();
        UserFormSection user = categories.getUserForms();
        ModelPackSelection.Commit selection = staged.selection();
        Set<String> visible = Set.copyOf(BBSModClient.getModels().getAvailableKeys());
        Set<String> available = new HashSet<>(visible);
        available.addAll(selection.models());
        Set<String> referenced = new HashSet<>();
        selection.categories().forEach(category -> category.members().forEach(member -> referenced.add(member.modelKey())));
        ModelPackSources sources = new ModelPackSources();
        for (ModelPackManifest.Model model : preview.inspection().manifest().entries())
        {
            if (model.isBuiltIn() && referenced.contains(model.modelKey()))
            {
                if (!sources.builtInStatus(model).kind().reusable())
                {
                    throw new ModelPackException(TARGET_CONFLICT, model.modelKey() + " · " + model.pluginId());
                }
                available.add(model.modelKey());
            }
        }
        for (ModelPackManifest.Category category : selection.categories())
        {
            for (ModelPackManifest.Member member : category.members())
            {
                if (!available.contains(member.modelKey()))
                {
                    throw new ModelPackException(TARGET_CONFLICT, member.modelKey());
                }
            }
        }

        Path destination = preview.destination();
        List<CategoryFile> categoryFiles = prepareCategories(user, preview, selection.categories());
        List<Published> added = new ArrayList<>();
        List<UserFormCategory> registered = new ArrayList<>();
        boolean refreshing = false;
        user.flush();
        var writer = ((ModelPackUserSectionAccessor) user).bbspp$modelPackWriter();
        try
        {
            var future = writer.submit(() ->
            {
                checkArchiveStamp(staged);
                Map<String, ModelPackSelection.Conflict> conflicts = ModelPackSelection.conflicts(
                    destination, selection.models(), visible);
                if (!conflicts.isEmpty())
                {
                    throw new ModelPackException(TARGET_CONFLICT, conflicts.values().iterator().next().detail());
                }
                for (CategoryFile category : categoryFiles)
                {
                    if (Files.exists(category.file(), LinkOption.NOFOLLOW_LINKS))
                    {
                        throw new ModelPackException(TARGET_CONFLICT, category.file().toString());
                    }
                }
                publish(staged, destination, categoryFiles, added);
                return null;
            });
            awaitPublication(future);
            for (CategoryFile saved : categoryFiles)
            {
                UserFormCategory category = new UserFormCategory(IKey.constant(saved.title()), categories.preferences.visible(saved.id()), user);
                category.getDirectForms().addAll(saved.forms());
                user.categories.add(category);
                registered.add(category);
            }
            refreshing = true;
            refresh(categories, !selection.models().isEmpty());
            if (!selection.models().isEmpty())
            {
                rememberPublication(staged, destination, added);
            }
        }
        catch (IOException | RuntimeException e)
        {
            for (UserFormCategory category : registered)
            {
                user.categories.remove(category);
                categories.preferences.remove(category.visible.getId());
            }
            rollback(added, e);
            if (refreshing)
            {
                try
                {
                    refresh(categories, !selection.models().isEmpty());
                }
                catch (RuntimeException refreshFailure)
                {
                    e.addSuppressed(refreshFailure);
                }
            }
            if (e.getSuppressed().length == 0)
            {
                if (e instanceof ModelPackException pack)
                {
                    throw pack;
                }
                if (e instanceof FileAlreadyExistsException conflict)
                {
                    throw new ModelPackException(TARGET_CONFLICT, conflict.getFile(), conflict);
                }
            }
            throw new ModelPackException(INSTALL_FAILED, failureDetail(e), e);
        }
    }

    private static void awaitPublication(Future<?> future) throws IOException
    {
        boolean interrupted = false;
        try
        {
            while (true)
            {
                try
                {
                    future.get();
                    return;
                }
                catch (InterruptedException e)
                {
                    // The writer owns the paths until this future settles.
                    interrupted = true;
                }
                catch (ExecutionException e)
                {
                    if (e.getCause() instanceof IOException io)
                    {
                        throw io;
                    }
                    throw new IOException(e.getCause());
                }
            }
        }
        finally
        {
            if (interrupted)
            {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static List<CategoryFile> prepareCategories(UserFormSection user, Preview preview,
        List<ModelPackManifest.Category> source) throws IOException
    {
        if (user.categories.size() + source.size() > MAX_CATEGORIES)
        {
            throw new ModelPackException(LIMIT_EXCEEDED, Integer.toString(MAX_CATEGORIES));
        }
        Set<String> titles = new HashSet<>();
        for (UserFormCategory category : user.categories)
        {
            titles.add(category.title.get());
        }
        Set<String> sourceTitles = new HashSet<>();
        source.forEach(category -> sourceTitles.add(category.title()));
        List<CategoryFile> output = new ArrayList<>();
        for (ModelPackManifest.Category record : source)
        {
            String title = record.title();
            if (!titles.add(title))
            {
                int number = 2;
                do
                {
                    title = record.title() + " " + number++;
                }
                while (sourceTitles.contains(title) || !titles.add(title));
            }
            String id = UUID.randomUUID().toString();
            List<ModelForm> forms = record.members().stream().map(preview.forms()::get).toList();
            UserFormCategory category = new UserFormCategory(IKey.constant(title), new ValueBoolean(id, true), user);
            category.getDirectForms().addAll(forms);
            String contents = DataToString.toString(category.toData(), true);
            Path file = UserFormSection.getUserCategoriesFile(user.categories.size() + output.size()).toPath().toAbsolutePath().normalize();
            output.add(new CategoryFile(file, id, title, forms, contents));
        }
        return output;
    }

    private static void publish(Staged staged, Path destination, List<CategoryFile> categories, List<Published> added)
        throws IOException
    {
        for (String root : staged.selection().roots())
        {
            Path source = ModelPackPaths.resolve(staged.folder(), root);
            Path target = ModelPackPaths.resolve(destination, root);
            ensureDirectory(target.getParent(), added);
            BasicFileAttributes identity = attributes(source);
            Files.move(source, target);
            added.add(new Published(target, identity, true));
        }
        for (CategoryFile category : categories)
        {
            Path file = category.file();
            ensureDirectory(file.getParent(), added);
            try (var output = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))
            {
                added.add(new Published(file, attributes(file), false));
                output.write(category.contents().getBytes(StandardCharsets.UTF_8));
            }
            if (!category.contents().equals(Files.readString(file, StandardCharsets.UTF_8)))
            {
                throw new IOException(file.toString());
            }
        }
    }

    private static void safeDirectory(Path directory) throws IOException
    {
        for (Path current = directory; current != null; current = current.getParent())
        {
            BasicFileAttributes attributes = attributes(current);
            if (!attributes.isDirectory() || attributes.isOther() || attributes.isSymbolicLink())
            {
                throw new ModelPackException(INVALID_PATH, current.toString());
            }
        }
    }

    private static void ensureDirectory(Path directory, List<Published> added) throws IOException
    {
        if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS))
        {
            ensureDirectory(directory.getParent(), added);
            Files.createDirectory(directory);
            added.add(new Published(directory, attributes(directory), false));
        }
        safeDirectory(directory);
    }

    private static BasicFileAttributes attributes(Path path) throws IOException
    {
        return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static void rollback(List<Published> added, Throwable failure)
    {
        for (int i = added.size() - 1; i >= 0; i--)
        {
            Published item = added.get(i);
            try
            {
                if (Files.notExists(item.path(), LinkOption.NOFOLLOW_LINKS))
                {
                    continue;
                }
                BasicFileAttributes now = attributes(item.path());
                BasicFileAttributes before = item.identity();
                boolean same = before.fileKey() == null ? now.creationTime().equals(before.creationTime())
                    : before.fileKey().equals(now.fileKey());
                if (!same)
                {
                    throw new IOException(item.path().toString());
                }
                if (item.tree())
                {
                    deleteTree(item.path());
                }
                else
                {
                    Files.delete(item.path());
                }
            }
            catch (IOException e)
            {
                failure.addSuppressed(new IOException(item.path().toString(), e));
            }
        }
    }

    private static void deleteTree(Path path) throws IOException
    {
        Files.walkFileTree(path, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException
            {
                if (failure != null)
                {
                    throw failure;
                }
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static String failureDetail(Throwable failure)
    {
        StringBuilder message = new StringBuilder(String.valueOf(failure.getMessage()));
        for (Throwable suppressed : failure.getSuppressed())
        {
            message.append('\n').append(suppressed.getMessage());
        }
        return message.toString();
    }

    private static void refresh(FormCategories categories, boolean modelsChanged)
    {
        if (!modelsChanged)
        {
            categories.markDirty();
            return;
        }
        BBSModClient.getModels().reload();
        for (FormSection section : ((ModelPackFormCategoriesAccessor) categories).bbspp$modelPackSections())
        {
            if (section instanceof ModelFormSection models)
            {
                Map<ModelIdentity, Form> existing = new HashMap<>();
                for (FormCategory category : models.getCategories())
                {
                    for (Form form : category.getForms())
                    {
                        if (form instanceof ModelForm model)
                        {
                            existing.put(new ModelIdentity(category.visible.getId(), model.model.get()), model);
                        }
                    }
                }
                models.initiate();
                for (FormCategory category : models.getCategories())
                {
                    category.getDirectForms().replaceAll(form -> form instanceof ModelForm model
                        ? existing.getOrDefault(new ModelIdentity(category.visible.getId(), model.model.get()), form) : form);
                }
            }
        }
        categories.markDirty();
    }

    private static void rememberPublication(Staged staged, Path destination, List<Published> added)
    {
        long now = System.nanoTime();
        publishedPaths.values().removeIf(expiry -> expiry - now <= 0);
        for (Published path : added)
        {
            if (path.path().startsWith(destination))
            {
                publishedPaths.put(path.path(), now + WATCH_WINDOW_NS);
            }
        }
        for (ModelPackArchive.FileEntry file : staged.inspection().files())
        {
            String relative = file.name().substring(ModelPackManifest.MODELS_PATH.length());
            for (String root : staged.selection().roots())
            {
                if (relative.equals(root) || ModelPackPaths.inside(relative, root))
                {
                    publishedPaths.put(destination.resolve(relative), now + WATCH_WINDOW_NS);
                    break;
                }
            }
        }
    }

    public static boolean alreadyRefreshed(Path path, WatchDogEvent event)
    {
        Path normalized = path.toAbsolutePath().normalize();
        if (event == WatchDogEvent.DELETED)
        {
            publishedPaths.remove(normalized);
        }
        if (event != WatchDogEvent.CREATED)
        {
            return false;
        }
        Long expiry = publishedPaths.get(normalized);
        return expiry != null && expiry - System.nanoTime() > 0 && Files.exists(path, LinkOption.NOFOLLOW_LINKS);
    }
}
