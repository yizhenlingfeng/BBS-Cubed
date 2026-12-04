package gbeic.bbsplusplus.client.modelpack;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class UIModelPackPreview extends UIElement
{
    private static final Set<String> PRESETS = Set.of("ik_presets.json", "physics_presets.json",
        "constraints_presets.json", "poses.json", "rig.json");
    private enum Tab { MODELS, CATEGORIES }
    enum Mark
    {
        CHECKED(Icons.CHECKMARK), UNCHECKED(Icons.SQUARE), LOCKED(Icons.LOCKED);

        final Icon icon;

        Mark(Icon icon)
        {
            this.icon = icon;
        }

        static Mark checked(boolean selected)
        {
            return selected ? CHECKED : UNCHECKED;
        }

        int color(boolean lit)
        {
            return this == CHECKED ? Colors.A100 | Colors.POSITIVE : RowStyle.iconColor(lit);
        }
    }

    record Row(String id, int depth, Icon icon, Mark mark, Boolean expanded, Runnable action) {}

    final ModelPackSelection selection;
    private final ModelPackManifest manifest;
    private final List<ModelPackArchive.FileEntry> files;
    private final Set<String> originalKeys;
    private final boolean importing;
    private final Map<String, ModelPackManifest.Model> models = new LinkedHashMap<>();
    private final Map<String, List<ModelPackManifest.Model>> folders = new LinkedHashMap<>();
    private final Map<String, Set<String>> modelChildren = new LinkedHashMap<>();
    private final Map<String, Set<ModelPackManifest.Category>> memberships = new LinkedHashMap<>();
    private final Map<String, Set<String>> presets = new LinkedHashMap<>();
    private final Set<String> expanded = new HashSet<>();
    private final UILabelList<Row> rows;
    private final UILabel summary;
    private final UIButton apply;
    private final UIIcon toggleAll;
    private final UITextbox filename;
    private UIOverlayPanel overlay;
    private Tab tab = Tab.MODELS;
    private boolean busy;

    static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.model_pack." + name);
    }

    UIModelPackPreview(String source, String destination, ModelPackManifest manifest,
        List<ModelPackArchive.FileEntry> files, Set<String> originalKeys, ModelPackSelection selection,
        Consumer<UIModelPackPreview> confirm)
    {
        this(source, destination, manifest, files, originalKeys, selection, false, confirm);
    }

    UIModelPackPreview(String source, String destination, ModelPackManifest manifest,
        List<ModelPackArchive.FileEntry> files, Set<String> originalKeys, ModelPackSelection selection,
        boolean inline, Consumer<UIModelPackPreview> confirm)
    {
        this.manifest = manifest;
        this.files = files;
        this.originalKeys = originalKeys;
        this.selection = selection;
        this.importing = selection != null;
        for (ModelPackManifest.Model model : manifest.entries())
        {
            this.models.put(model.modelKey(), model);
            this.folders.computeIfAbsent(model.folderCategory(), ignored -> new ArrayList<>()).add(model);
            addPath(this.modelChildren, model.modelKey());
        }
        for (ModelPackArchive.FileEntry entry : files)
        {
            String name = entry.name().substring(entry.name().lastIndexOf('/') + 1);
            if (!entry.directory() && PRESETS.contains(name))
            {
                this.presets.computeIfAbsent(ModelPackPaths.parent(entry.name()), ignored -> new LinkedHashSet<>())
                    .add(name.substring(0, name.length() - 5));
            }
        }
        for (ModelPackManifest.Category category : manifest.categories())
        {
            for (ModelPackManifest.Member member : category.members())
            {
                this.memberships.computeIfAbsent(member.modelKey(), ignored -> new LinkedHashSet<>()).add(category);
            }
        }

        if (!inline)
        {
            UILabel packageName = this.label(IKey.constant(source), 3);
            packageName.tooltip(packageName.label);
            this.add(packageName);
        }
        UILabel target = this.label(this.importing ? key("target").format(destination) : key("external"), inline ? 1 : 17);
        target.tooltip(target.label);
        int toolbarY = inline ? 18 : 34;
        UIButton models = this.tabButton("models", toolbarY, () -> this.show(Tab.MODELS, null));
        UIButton categories = this.tabButton("categories", toolbarY, () -> this.show(Tab.CATEGORIES, null));
        if (this.importing)
        {
            models.x(6).w(0.5F, -20);
            categories.x(0.5F, -10).w(0.5F, -20);
        }
        else
        {
            models.x(6).w(0.25F, -10);
            categories.x(0.25F, 6).w(0.29F, -10);
        }
        this.toggleAll = new UIIcon(Icons.SQUARE, ignored -> this.toggleAllModels());
        this.toggleAll.relative(this).x(1F, -26).y(toolbarY).wh(20, 20);
        this.rows = new PreviewRows(list ->
        {
            if (!this.busy && !list.isEmpty() && list.get(0).value.action() != null)
            {
                list.get(0).value.action().run();
            }
        });
        this.rows.background();
        int rowsY = toolbarY + 24;
        this.rows.relative(this).xy(6, rowsY).w(1F, -12).h(1F, -rowsY - (this.importing ? 50 : 74));
        this.summary = UI.label(IKey.EMPTY);
        this.summary.relative(this).x(6).y(1F, this.importing ? -48 : -72).w(1F, -12).h(20);
        this.filename = new UITextbox(160, value -> this.updateSummary());
        this.filename.relative(this).x(6).y(1F, -48).w(1F, -12).h(18);
        this.filename.setVisible(!this.importing);
        this.filename.setText("bbs-model-pack.zip");
        this.filename.tooltip(key("filename"));
        this.apply = new UIButton(key(this.importing ? "install" : "save"), button -> confirm.accept(this));
        this.apply.relative(this).x(1F, -6).anchorX(1F).y(1F, -26).w(inline ? 1F : 0.68F, inline ? -12 : 0).h(20);
        this.apply.tooltip(() -> this.apply.label.get());
        this.add(target, models, categories, this.toggleAll, this.rows, this.summary, this.filename, this.apply);
        if (!inline)
        {
            UIButton cancel = new UIButton(key("cancel"), button -> this.close());
            cancel.relative(this).x(6).y(1F, -26).w(0.32F, -16).h(20);
            this.add(cancel);
        }
        this.rebuild(null);
    }

    private UILabel label(IKey text, int y)
    {
        UILabel label = UI.label(text);
        label.relative(this).xy(6, y).w(1F, -12).h(14);
        return label;
    }

    private UIButton tabButton(String title, int y, Runnable action)
    {
        IKey label = key(title);
        UIButton button = new UIButton(label, ignored -> action.run());
        button.relative(this).y(y).h(20);
        button.tooltip(label);
        return button;
    }

    UIOverlayPanel asOverlay()
    {
        this.overlay = new UIOverlayPanel(key(this.importing ? "import" : "export"));
        this.full(this.overlay.content);
        this.overlay.content.add(this);
        return this.overlay;
    }

    boolean isOpen()
    {
        return this.hasParent() && (this.overlay == null || this.overlay.hasParent());
    }

    void close()
    {
        this.overlay.close();
    }

    String filename()
    {
        return this.filename.getText().trim();
    }

    void busy(boolean value)
    {
        this.busy = value;
        this.updateSummary();
    }

    private void toggleAllModels()
    {
        this.selection.selectAll(!this.selection.allModelsSelected());
        this.rebuild(null);
    }

    private void toggleModel(String id)
    {
        this.selection.select(id, !this.selection.selected(id));
        this.rebuild(null);
    }

    private void show(Tab tab, String focus)
    {
        if (this.busy)
        {
            return;
        }
        this.tab = tab;
        this.rows.scroll.setScroll(0);
        this.rebuild(focus);
    }

    private void rebuild(String focus)
    {
        List<Label<Row>> lines = new ArrayList<>();
        if (this.tab == Tab.MODELS)
        {
            this.modelRows(lines, "", 0);
        }
        else
        {
            this.categories(lines);
        }
        this.rows.setList(lines);
        this.rows.deselect();
        if (focus != null)
        {
            lines.stream().filter(line -> focus.equals(line.value.id())).findFirst().ifPresent(this.rows::setCurrentScroll);
        }
        this.updateSummary();
    }

    private void updateSummary()
    {
        if (this.apply == null)
        {
            return;
        }
        int models = this.manifest.entries().size();
        int categories = this.manifest.categories().size();
        int members = this.manifest.categories().stream().mapToInt(category -> category.members().size()).sum();
        if (this.importing)
        {
            ModelPackSelection.Commit chosen = this.selection.freeze();
            this.summary.label = key("counts").format(chosen.models().size(), chosen.categories().size(), chosen.members());
            this.apply.label = key("install_counts").format(chosen.models().size(), chosen.categories().size(), chosen.members());
            this.apply.setEnabled(!this.busy && !chosen.isEmpty());
            boolean allSelected = this.selection.allModelsSelected();
            this.toggleAll.both(Mark.checked(allSelected).icon);
            this.toggleAll.tooltip(key(allSelected ? "clear" : "all"));
        }
        else
        {
            this.summary.label = key("counts").format(models, categories, members);
            this.apply.setEnabled(!this.busy && !this.filename().isEmpty());
        }
        if (this.busy)
        {
            this.summary.label = key("working");
        }
        this.toggleAll.setVisible(this.importing);
        this.toggleAll.setEnabled(this.importing && !this.busy && this.selection.hasSelectableModels());
        this.filename.setEnabled(!this.importing && !this.busy);
    }

    private void modelRows(List<Label<Row>> lines, String parent, int depth)
    {
        for (String path : this.modelChildren.getOrDefault(parent, Set.of()))
        {
            ModelPackManifest.Model model = this.models.get(path);
            if (model == null)
            {
                row(lines, name(path), depth, Icons.FOLDER, null);
            }
            else
            {
                this.modelRow(lines, model, depth);
            }
            this.modelRows(lines, path, depth + 1);
        }
    }

    private void modelRow(List<Label<Row>> lines, ModelPackManifest.Model model, int depth)
    {
        String id = model.modelKey();
        ModelPackSelection.Conflict conflict = this.importing ? this.selection.conflicts().get(id) : null;
        Mark mark = null;
        if (this.importing)
        {
            mark = conflict != null ? Mark.LOCKED : Mark.checked(this.selection.selected(id));
        }
        String nested = !this.importing && !model.isBuiltIn() && !this.originalKeys.contains(id)
            ? " · " + key("nested").get() : "";
        Runnable toggle = this.importing && conflict == null ? () -> this.toggleModel(id) : null;
        row(lines, name(id) + nested, new Row(id, depth, Icons.BLOCK, mark, null, toggle));
        if (conflict != null)
        {
            String message = key("conflict_" + conflict.kind().name().toLowerCase(java.util.Locale.ROOT)).format(conflict.detail()).get();
            row(lines, message, depth + 1, conflict.kind().reusable() ? Icons.LINK : Icons.EXCLAMATION, null);
        }
        else if (model.isBuiltIn())
        {
            row(lines, key("builtin_plugin").format(model.pluginId()).get(), depth + 1, Icons.LINK, null);
        }
        Set<String> names = this.presets.get(model.path());
        if (names != null)
        {
            List<String> titles = names.stream().map(name -> key("preset_" + name).get()).toList();
            row(lines, key("presets").format(String.join(" · ", titles)).get(), depth + 1, null, null);
        }
        for (ModelPackManifest.Category category : this.memberships.getOrDefault(id, Set.of()))
        {
            String target = userId(category);
            row(lines, key("user_category").format(category.title()).get(), depth + 1, Icons.LINK, () ->
            {
                this.expanded.add(target);
                this.show(Tab.CATEGORIES, target);
            });
        }
        if (!model.isBuiltIn())
        {
            String details = "files/" + id;
            this.expansion(lines, details, key("files").get(), depth + 1, Icons.FOLDER);
            if (this.expanded.contains(details))
            {
                this.fileRows(lines, model.path() + "/", depth + 2);
            }
        }
    }

    private void fileRows(List<Label<Row>> lines, String prefix, int depth)
    {
        Map<String, Set<String>> children = new LinkedHashMap<>();
        Set<String> directories = new HashSet<>();
        int count = 0;
        for (ModelPackArchive.FileEntry file : this.files)
        {
            if (file.name().startsWith(prefix))
            {
                String path = file.name().substring(prefix.length());
                addPath(children, path);
                if (file.directory())
                {
                    directories.add(path);
                }
                else
                {
                    count++;
                }
            }
        }
        row(lines, key("files_count").format(count).get(), depth, null, null);
        appendFiles(lines, children, directories, "", depth);
    }

    private static void appendFiles(List<Label<Row>> lines, Map<String, Set<String>> children, Set<String> directories,
        String parent, int depth)
    {
        for (String path : children.getOrDefault(parent, Set.of()))
        {
            boolean directory = directories.contains(path) || children.containsKey(path);
            row(lines, name(path), depth, directory ? Icons.FOLDER : Icons.FILE, null);
            appendFiles(lines, children, directories, path, depth + 1);
        }
    }

    private static void addPath(Map<String, Set<String>> children, String path)
    {
        while (!path.isEmpty())
        {
            String parent = ModelPackPaths.parent(path);
            if (!children.computeIfAbsent(parent, ignored -> new LinkedHashSet<>()).add(path))
            {
                return;
            }
            path = parent;
        }
    }

    private static String name(String path)
    {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private void categories(List<Label<Row>> lines)
    {
        this.folderCategory(lines, "", 0);
        this.folderCategories(lines, "", 0);
        for (ModelPackManifest.Category category : this.manifest.categories())
        {
            String id = userId(category);
            List<ModelPackManifest.Member> effective = this.importing ? this.selection.members(category) : category.members();
            if (this.importing)
            {
                Mark mark = Mark.checked(this.selection.categorySelected(category.sourceId()));
                row(lines, key("user_category").format(category.title()).get(), new Row(null, 0, Icons.FOLDER, mark, null, () ->
                {
                    this.selection.selectCategory(category.sourceId(), !this.selection.categorySelected(category.sourceId()));
                    this.rebuild(null);
                }));
            }
            int depth = this.importing ? 1 : 0;
            this.expansion(lines, id, (this.importing ? "" : category.title() + " · ")
                + key("category_counts").format(category.members().size(), effective.size()).get(), depth, this.importing ? null : Icons.FOLDER);
            if (this.expanded.contains(id))
            {
                Set<String> included = new HashSet<>();
                effective.forEach(member -> included.add(member.modelKey()));
                for (ModelPackManifest.Member member : category.members())
                {
                    String title = member.formData().has("name") && member.formData().get("name").isJsonPrimitive()
                        ? member.formData().get("name").getAsString() : "";
                    String display = title.isBlank() ? member.modelKey() : title + " · " + member.modelKey();
                    this.memberRow(lines, member.modelKey(), display, included.contains(member.modelKey()), depth + 1);
                }
            }
        }
    }

    private void folderCategories(List<Label<Row>> lines, String parent, int depth)
    {
        for (String path : this.modelChildren.getOrDefault(parent, Set.of()))
        {
            if (this.modelChildren.containsKey(path))
            {
                this.folderCategory(lines, path, depth);
                this.folderCategories(lines, path, depth + 1);
            }
        }
    }

    private void folderCategory(List<Label<Row>> lines, String path, int depth)
    {
        String title = path.isEmpty() ? key("root").get() : name(path);
        List<ModelPackManifest.Model> members = this.folders.get(path);
        if (members == null)
        {
            if (!path.isEmpty())
            {
                row(lines, title, depth, Icons.FOLDER, null);
            }
            return;
        }
        String id = "folder/" + path;
        long effective = members.stream().filter(this::includesFolderModel).count();
        this.expansion(lines, id, key("folder_category").format(title, members.size(), effective).get(), depth, Icons.FOLDER);
        if (this.expanded.contains(id))
        {
            for (ModelPackManifest.Model model : members)
            {
                String modelKey = model.modelKey();
                this.memberRow(lines, modelKey, name(modelKey), this.includesFolderModel(model), depth + 1);
            }
        }
    }

    private boolean includesFolderModel(ModelPackManifest.Model model)
    {
        if (!this.importing || this.selection.selected(model.modelKey()))
        {
            return true;
        }
        var conflict = this.selection.conflicts().get(model.modelKey());
        return model.isBuiltIn() && conflict != null && conflict.kind().reusable();
    }

    private void memberRow(List<Label<Row>> lines, String modelKey, String title, boolean included, int depth)
    {
        Mark mark = Mark.checked(included);
        Runnable action;
        if (this.importing)
        {
            var conflict = this.selection.conflicts().get(modelKey);
            action = null;
            if (conflict == null)
            {
                mark = Mark.checked(this.selection.selected(modelKey));
                action = () -> this.toggleModel(modelKey);
            }
            else if (!conflict.kind().reusable())
            {
                mark = Mark.LOCKED;
            }
        }
        else
        {
            action = () -> this.show(Tab.MODELS, modelKey);
        }
        row(lines, title, new Row(null, depth, Icons.LINK, mark, null, action));
    }

    private void expansion(List<Label<Row>> lines, String id, String label, int depth, Icon icon)
    {
        row(lines, label, new Row(id, depth, icon, null, this.expanded.contains(id), () ->
        {
            if (!this.expanded.remove(id))
            {
                this.expanded.add(id);
            }
            this.rebuild(null);
        }));
    }

    private static String userId(ModelPackManifest.Category category)
    {
        return "user/" + category.sourceId();
    }

    private static void row(List<Label<Row>> lines, String title, int depth, Icon icon, Runnable action)
    {
        row(lines, title, new Row(null, depth, icon, null, null, action));
    }

    private static void row(List<Label<Row>> lines, String title, Row row)
    {
        lines.add(new Label<>(IKey.constant(title), row));
    }

    static final class PreviewRows extends UILabelList<Row>
    {
        private PreviewRows(Consumer<List<Label<Row>>> callback)
        {
            super(callback);
        }

        @Override
        protected int indent(Label<Row> element)
        {
            return Math.min(element.value.depth() * 12, this.area.w / 2);
        }

        @Override
        protected void renderElementPart(UIContext context, Label<Row> element, int i, int x, int y, boolean hover, boolean selected)
        {
            Row row = element.value;
            boolean lit = hover || selected;
            int iconColor = RowStyle.iconColor(lit);
            int left = x + this.rowContentX(element);
            float centerY = y + this.rowHeight() / 2F;
            if (row.expanded() != null)
            {
                UISection.renderArrow(context, left + ARROW_SLOT / 2F, centerY, row.expanded(), iconColor);
                left += ARROW_SLOT;
            }
            if (row.mark() != null)
            {
                Mark mark = row.mark();
                context.batcher.icon(mark.icon, mark.color(lit), left, centerY, 0F, 0.5F);
                left += ICON_SLOT + ICON_GAP;
            }
            if (row.icon() != null)
            {
                context.batcher.icon(row.icon(), iconColor, left, centerY, 0F, 0.5F);
                left += ICON_SLOT + ICON_GAP;
            }

            int textY = y + (this.rowHeight() - context.batcher.getFont().getHeight()) / 2;
            context.batcher.textShadow(this.elementToString(context, i, element), left, textY, RowStyle.textColor(lit));
        }
    }
}
