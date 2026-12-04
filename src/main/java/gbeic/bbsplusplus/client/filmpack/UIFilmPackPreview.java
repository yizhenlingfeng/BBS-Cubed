package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class UIFilmPackPreview extends UIOverlayPanel
{
    private static final float FOOTER_SPLIT = 0.58F;
    private static final String DEFAULT_FILENAME = "film-pack.zip";

    private final UILabel summary;
    private final UILabel size;
    private final UIButton films;
    private final UIButton resources;
    private final UIToggle bindWorld;
    private final UIToggle modelPack;
    private final UIToggle particlePack;
    private final UILabel filenameLabel;
    private final UITextbox filename;
    private final UIButton save;
    private final boolean canBind;
    private final Rows rows;
    private final Set<Node> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Node> filmTree = new ArrayList<>();
    private final List<Node> resourceTree = new ArrayList<>();
    private boolean byResource;
    private boolean hasModels;
    private boolean hasParticles;
    private FilmPackScan.Report report;

    record Options(boolean bindWorld, boolean modelPack, boolean particlePack, String filename) {}

    private record Node(IKey text, Icon icon, List<Node> children, IKey tooltip)
    {
        Node(IKey text, Icon icon, List<Node> children)
        {
            this(text, icon, children, IKey.EMPTY);
        }

        Node(IKey text, Icon icon)
        {
            this(text, icon, new ArrayList<>());
        }
    }

    private record DependencyId(String id, boolean plugin) {}

    private static final class Dependency
    {
        private final Map<FilmPackScan.Entry, Set<String>> uses = new LinkedHashMap<>();

        Node node()
        {
            FilmPackScan.Entry entry = this.uses.keySet().iterator().next();
            FilmPackAssets.Plugin plugin = entry.plugin();

            if (plugin != null)
            {
                if (plugin.id().equals("minecraft"))
                {
                    return new Node(IKey.constant("Minecraft " + FilmPackMenus.minecraftVersion()), icon(entry), List.of());
                }

                List<String> modelIds = this.uses.keySet().stream()
                    .filter(asset -> asset.kind() == FilmPackScan.Kind.MODEL)
                    .map(FilmPackScan.Entry::name)
                    .distinct()
                    .toList();
                IKey tooltip = modelIds.isEmpty() ? IKey.EMPTY : IKey.constant(String.join("\n", modelIds));
                return new Node(IKey.constant(plugin.id()), icon(entry), List.of(), tooltip);
            }

            List<String> details = new ArrayList<>();
            this.uses.forEach((asset, locations) ->
            {
                details.add(label(asset).get());
                details.addAll(locations);
            });
            return new Node(label(entry), icon(entry), List.of(), IKey.constant(String.join("\n", details)));
        }
    }

    private record Row(Node node, int depth, boolean expanded) {}

    static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.film_pack." + name);
    }

    UIFilmPackPreview(int selected, FilmPackWorld world, BiConsumer<FilmPackScan.Report, Options> confirm)
    {
        super(key("export"));
        this.summary = UI.label(key("progress").format(0, selected));
        this.summary.relative(this.content).xy(6, 5).w(1F, -12).h(16);
        this.size = UI.label(IKey.EMPTY);
        this.size.relative(this.content).xy(6, 22).w(1F, -12).h(16);
        this.films = this.tab("films", 6, false);
        this.resources = this.tab("resources", 114, true);
        this.canBind = world != null;
        this.bindWorld = new UIToggle(key("bind_world"), null);
        this.bindWorld.relative(this.content).x(6).y(1F, -70).w(FOOTER_SPLIT, -9).h(18);
        this.bindWorld.tooltip(this.canBind ? key("world_hint").format(world.name()) : key("world_unavailable"));
        this.modelPack = new UIToggle(key("model_pack"), null);
        this.modelPack.relative(this.content).x(6).y(1F, -48).w(FOOTER_SPLIT, -9).h(18);
        this.particlePack = new UIToggle(key("particle_pack"), null);
        this.particlePack.relative(this.content).x(6).y(1F, -26).w(FOOTER_SPLIT, -9).h(18);
        this.filenameLabel = UI.label(key("filename"));
        this.filenameLabel.relative(this.content).x(FOOTER_SPLIT, 3).y(1F, -70).w(1F - FOOTER_SPLIT, -9).h(18);
        this.filename = new UITextbox(160, null).placeholder(IKey.constant(DEFAULT_FILENAME));
        this.filename.relative(this.content).x(FOOTER_SPLIT, 3).y(1F, -48).w(1F - FOOTER_SPLIT, -9).h(18);
        this.filename.setText(DEFAULT_FILENAME);
        this.save = new UIButton(key("save"), ignored ->
        {
            String name = this.filename.getText().strip();
            confirm.accept(this.report, new Options(this.canBind && this.bindWorld.getValue(),
                this.hasModels && this.modelPack.getValue(), this.hasParticles && this.particlePack.getValue(),
                name.isEmpty() ? DEFAULT_FILENAME : name));
        });
        this.save.relative(this.content).x(FOOTER_SPLIT, 3).y(1F, -26).w(1F - FOOTER_SPLIT, -9).h(20);
        this.rows = new Rows(items ->
        {
            if (!items.isEmpty())
            {
                Node node = items.get(0).value.node();
                if (!node.children().isEmpty())
                {
                    if (!this.expanded.remove(node))
                    {
                        this.expanded.add(node);
                    }
                    this.rebuild();
                }
            }
        });
        this.rows.background();
        this.rows.relative(this.content).xy(6, 65).w(1F, -12).h(1F, -141);
        this.content.add(this.summary, this.size, this.films, this.resources, this.rows,
            this.bindWorld, this.modelPack, this.particlePack, this.filenameLabel, this.filename, this.save);
        this.films.setVisible(false);
        this.resources.setVisible(false);
        this.bindWorld.setVisible(false);
        this.modelPack.setVisible(false);
        this.particlePack.setVisible(false);
        this.filenameLabel.setVisible(false);
        this.filename.setVisible(false);
        this.save.setVisible(false);
        this.busy(true);
    }

    private UIButton tab(String name, int x, boolean resources)
    {
        UIButton button = new UIButton(key(name), ignored ->
        {
            this.byResource = resources;
            this.rows.scroll.setScroll(0);
            this.rebuild();
        });
        button.relative(this.content).xy(x, 41).w(102).h(18);
        return button;
    }

    void progress(int finished, int known)
    {
        this.summary.label = key("progress").format(finished, known);
    }

    void fail(String reason, String detail)
    {
        this.summary.label = key("scan_failed");
        this.size.label = key(reason).format(detail);
    }

    void busy(boolean busy)
    {
        this.bindWorld.setEnabled(this.canBind && !busy);
        this.modelPack.setEnabled(this.hasModels && !busy);
        this.particlePack.setEnabled(this.hasParticles && !busy);
        this.filename.setEnabled(!busy);
        this.save.setEnabled(!busy);
        this.save.label = key(busy ? "saving" : "save");
    }

    void show(FilmPackScan.Report report)
    {
        this.report = report;
        this.hasModels = !report.localModels().isEmpty();
        this.hasParticles = !report.particles().isEmpty();
        this.bindWorld.setValue(this.canBind);
        this.modelPack.setValue(this.hasModels);
        this.particlePack.setValue(this.hasParticles);
        this.summary.label = key("summary").format(report.selected(), report.films().size() - report.selected(),
            report.modelFiles().size(), report.assetFiles().size());
        this.size.label = key("size").format(String.format("%,d", report.bytes()));
        Map<DependencyId, Dependency> dependencies = new LinkedHashMap<>();
        for (FilmPackScan.Film film : report.films())
        {
            for (FilmPackScan.Use use : film.uses())
            {
                String from = key("dependency").format(film.entry().name(), use.location()).get();
                addDependency(dependencies, use.entry(), from);
                for (FilmPackScan.Entry file : report.modelFiles().getOrDefault(use.entry(), Set.of()))
                {
                    addDependency(dependencies, file, from);
                }
            }
            String[] path = film.entry().name().split("/");
            List<Node> parent = folder(this.filmTree, path);
            IKey name = film.selected() ? IKey.constant(path[path.length - 1]) : key("related").format(path[path.length - 1]);
            Node movie = new Node(name, Icons.FILM, details(film.contents()));
            parent.add(movie);
            if (film.selected())
            {
                this.expanded.add(movie);
            }
        }
        dependencies.values().forEach(dependency -> this.resourceTree.add(dependency.node()));
        this.films.setVisible(true);
        this.resources.setVisible(true);
        this.bindWorld.setVisible(true);
        this.modelPack.setVisible(true);
        this.modelPack.tooltip(key(this.hasModels ? "model_pack_hint" : "model_pack_unavailable"));
        this.particlePack.setVisible(true);
        this.particlePack.tooltip(this.hasParticles ? key("particle_pack_hint").format(report.particles().size())
            : key("particle_pack_unavailable"));
        this.filenameLabel.setVisible(true);
        this.filename.setVisible(true);
        this.save.setVisible(true);
        this.busy(false);
        this.rebuild();
    }

    private static void addDependency(Map<DependencyId, Dependency> dependencies, FilmPackScan.Entry entry, String location)
    {
        FilmPackAssets.Plugin plugin = entry.plugin();
        DependencyId id = plugin == null ? new DependencyId(entry.name(), false) : new DependencyId(plugin.id(), true);
        dependencies.computeIfAbsent(id, ignored -> new Dependency()).uses
            .computeIfAbsent(entry, ignored -> new LinkedHashSet<>()).add(location);
    }

    private static List<Node> details(FilmPackContents contents)
    {
        List<Node> details = new ArrayList<>();
        List<Node> camera = contents.camera().stream().map(UIFilmPackPreview::clip).toList();
        details.add(new Node(key("camera").format(camera.size()), Icons.FILM, camera));

        List<Node> replays = new ArrayList<>();
        for (FilmPackContents.Replay replay : contents.replays())
        {
            IKey name = replay.name().isBlank() ? key("unnamed_replay").format(replays.size() + 1) : IKey.constant(replay.name());
            List<Node> actions = replay.actions().stream().map(UIFilmPackPreview::clip).toList();
            replays.add(new Node(key("replay").format(name.get(), replay.keyframes(), actions.size()), Icons.FILM, actions));
        }
        details.add(new Node(key("replays").format(replays.size(), contents.keyframes()), Icons.FILM, replays));
        if (!contents.markers().isEmpty())
        {
            List<Node> markers = contents.markers().stream().map(marker -> new Node(key("marker").format(marker.tick(),
                marker.title().isBlank() ? key("unnamed_marker").get() : marker.title()), Icons.FILE)).toList();
            details.add(new Node(key("markers").format(markers.size()), Icons.FILE, markers));
        }
        if (!contents.replayFolders().isEmpty())
        {
            List<Node> folders = contents.replayFolders().stream().map(path -> new Node(IKey.constant(path), Icons.FOLDER)).toList();
            details.add(new Node(key("replay_folders").format(folders.size()), Icons.FOLDER, folders));
        }
        if (!contents.settings().isEmpty())
        {
            List<Node> settings = contents.settings().stream().map(setting -> new Node(setting.value().isEmpty()
                ? IKey.constant(setting.name()) : key("setting").format(setting.name(), setting.value()), Icons.FILE)).toList();
            details.add(new Node(key("settings").format(settings.size()), Icons.FILE, settings));
        }
        return details;
    }

    private static Node clip(FilmPackContents.Clip clip)
    {
        IKey name = clip.title().isBlank() ? IKey.constant(clip.type()) : key("clip_name").format(clip.title(), clip.type());
        return new Node(key("clip").format(clip.tick(), name.get()), Icons.FILM);
    }

    private List<Node> folder(List<Node> tree, String[] path)
    {
        for (int i = 0; i + 1 < path.length; i++)
        {
            String name = path[i];
            Node branch = tree.stream().filter(node -> node.icon() == Icons.FOLDER && node.text().get().equals(name)).findFirst().orElse(null);
            if (branch == null)
            {
                branch = new Node(IKey.constant(name), Icons.FOLDER);
                tree.add(branch);
                this.expanded.add(branch);
            }
            tree = branch.children();
        }
        return tree;
    }

    private static IKey label(FilmPackScan.Entry entry)
    {
        return entry.reason().isEmpty() ? IKey.constant(entry.name()) : key(entry.reason()).format(entry.name());
    }

    private static Icon icon(FilmPackScan.Entry entry)
    {
        return switch (entry.kind())
        {
            case FILM -> Icons.FILM;
            case MODEL -> Icons.FOLDER;
            case PARTICLE -> Icons.MATERIAL;
            case FILE, WORLD_STRUCTURE -> Icons.FILE;
            case EXTERNAL -> Icons.LINK;
            case MISSING -> Icons.CLOSE;
        };
    }

    private void rebuild()
    {
        this.films.setEnabled(this.byResource);
        this.resources.setEnabled(!this.byResource);
        List<Label<Row>> labels = new ArrayList<>();
        this.flatten(this.byResource ? this.resourceTree : this.filmTree, 0, labels);
        this.rows.setList(labels);
    }

    private void flatten(List<Node> tree, int depth, List<Label<Row>> labels)
    {
        for (Node node : tree)
        {
            boolean open = this.expanded.contains(node);
            labels.add(new Label<>(node.text(), new Row(node, depth, open)));
            if (open)
            {
                this.flatten(node.children(), depth + 1, labels);
            }
        }
    }

    private static final class Rows extends UILabelList<Row>
    {
        private IKey hovered = IKey.EMPTY;

        Rows(Consumer<List<Label<Row>>> callback)
        {
            super(callback);
        }

        @Override
        protected int indent(Label<Row> element)
        {
            return Math.min(element.value.depth() * 12, this.area.w / 2);
        }

        @Override
        public void render(UIContext context)
        {
            this.hovered = IKey.EMPTY;
            super.render(context);
        }

        @Override
        public void renderTooltip(UIContext context, Area area)
        {
            if (this.hovered != IKey.EMPTY)
            {
                var tooltip = new LabelTooltip(this.hovered, Math.min(420, this.area.w), Direction.BOTTOM);
                context.tooltip.render(tooltip, context);
            }
        }

        @Override
        protected void renderElementPart(UIContext context, Label<Row> element, int i, int x, int y, boolean hover, boolean selected)
        {
            Row row = element.value;
            if (hover && this.area.isInside(context) && row.node().tooltip() != IKey.EMPTY)
            {
                this.hovered = row.node().tooltip();
                context.tooltip.set(context, this);
                context.tooltip.area.set(context.globalX(x), context.globalY(y), this.area.w, this.rowHeight());
            }
            boolean lit = hover || selected;
            int color = RowStyle.iconColor(lit);
            int left = x + this.rowContentX(element);
            float center = y + this.rowHeight() / 2F;
            if (!row.node().children().isEmpty())
            {
                UISection.renderArrow(context, left + ARROW_SLOT / 2F, center, row.expanded(), color);
                left += ARROW_SLOT;
            }
            context.batcher.icon(row.node().icon(), color, left, center, 0F, 0.5F);
            int textY = y + (this.rowHeight() - context.batcher.getFont().getHeight()) / 2;
            context.batcher.textShadow(this.elementToString(context, i, element), left + ICON_SLOT + ICON_GAP, textY, RowStyle.textColor(lit));
        }
    }
}
