package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

final class UIFilmPackPreview extends UIOverlayPanel
{
    private final UILabel summary;
    private final UILabel size;
    private final UIButton films;
    private final UIButton resources;
    private final Rows rows;
    private final Set<Node> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Node> filmTree = new ArrayList<>();
    private final List<Node> resourceTree = new ArrayList<>();
    private boolean byResource;

    private record Node(IKey text, Icon icon, List<Node> children)
    {
        Node(IKey text, Icon icon)
        {
            this(text, icon, new ArrayList<>());
        }
    }

    private record Row(Node node, int depth, boolean expanded) {}

    static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.film_pack." + name);
    }

    UIFilmPackPreview(int selected)
    {
        super(key("export"));
        this.summary = UI.label(key("progress").format(0, selected));
        this.summary.relative(this.content).xy(6, 5).w(1F, -12).h(16);
        this.size = UI.label(IKey.EMPTY);
        this.size.relative(this.content).xy(6, 22).w(1F, -12).h(16);
        this.films = this.tab("films", 6, false);
        this.resources = this.tab("resources", 114, true);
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
        this.rows.relative(this.content).xy(6, 65).w(1F, -12).h(1F, -71);
        this.content.add(this.summary, this.size, this.films, this.resources, this.rows);
        this.films.setVisible(false);
        this.resources.setVisible(false);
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

    void show(FilmPackScan.Report report)
    {
        this.summary.label = key("summary").format(report.selected(), report.films().size() - report.selected(),
            report.modelFiles().size(), report.files().size());
        this.size.label = key("size").format(String.format("%,d", report.bytes()));
        Map<FilmPackScan.Entry, List<Node>> references = new LinkedHashMap<>();
        for (FilmPackScan.Film film : report.films())
        {
            List<Node> dependencies = new ArrayList<>();
            for (FilmPackScan.Use use : film.uses())
            {
                dependencies.add(new Node(key("dependency").format(label(use.entry()).get(), use.location()), icon(use.entry())));
                Node from = new Node(key("dependency").format(film.entry().name(), use.location()), Icons.FILM);
                references.computeIfAbsent(use.entry(), ignored -> new ArrayList<>()).add(from);
                for (FilmPackScan.Entry file : report.modelFiles().getOrDefault(use.entry(), Set.of()))
                {
                    references.computeIfAbsent(file, ignored -> new ArrayList<>()).add(from);
                }
            }
            String[] path = film.entry().name().split("/");
            List<Node> parent = folder(this.filmTree, path);
            IKey name = film.selected() ? IKey.constant(path[path.length - 1]) : key("related").format(path[path.length - 1]);
            parent.add(new Node(name, Icons.FILM, dependencies));
        }
        for (var model : report.modelFiles().entrySet())
        {
            List<Node> children = new ArrayList<>(references.getOrDefault(model.getKey(), List.of()));
            for (FilmPackScan.Entry file : model.getValue())
            {
                children.add(new Node(label(file), Icons.FILE, references.getOrDefault(file, List.of())));
            }
            this.resourceTree.add(new Node(label(model.getKey()), Icons.FOLDER, children));
        }
        references.forEach((entry, uses) ->
        {
            if (entry.kind() != FilmPackScan.Kind.MODEL && entry.kind() != FilmPackScan.Kind.FILM)
            {
                this.resourceTree.add(new Node(label(entry), icon(entry), uses));
            }
        });
        this.films.setVisible(true);
        this.resources.setVisible(true);
        this.rebuild();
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
            case FILE -> Icons.FILE;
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
        protected void renderElementPart(UIContext context, Label<Row> element, int i, int x, int y, boolean hover, boolean selected)
        {
            Row row = element.value;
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
