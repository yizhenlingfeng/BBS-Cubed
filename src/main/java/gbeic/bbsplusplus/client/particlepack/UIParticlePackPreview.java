package gbeic.bbsplusplus.client.particlepack;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UILabelList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.RowStyle;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

final class UIParticlePackPreview extends UIElement
{
    private record Row(int depth, Icon icon, String particle) {}

    private final ParticlePackArchive.Pack pack;
    private final boolean importing;
    private final Map<String, ParticlePackFiles.Status> files;
    private final Set<String> available;
    private final Set<String> selected;
    private final Rows rows;
    private final UILabel summary;
    private final UIIcon toggleAll;
    private final UIButton apply;
    private UIOverlayPanel overlay;
    private boolean busy;

    static IKey key(String name)
    {
        return L10n.lang("bbspp.ui.particle_pack." + name);
    }

    UIParticlePackPreview(String source, ParticlePackArchive.Pack pack, Map<String, ParticlePackFiles.Status> files,
        boolean inline, Consumer<UIParticlePackPreview> confirm) throws IOException
    {
        this.pack = pack;
        this.importing = files != null;
        this.files = files == null ? Map.of() : files;
        this.available = ParticlePackFiles.installable(pack, this.files);
        this.selected = new LinkedHashSet<>(this.available);

        UILabel location = UI.label(inline ? key("import_preview") : IKey.constant(source));
        location.tooltip(location.label);
        location.relative(this).xy(6, 4).w(1F, this.importing ? -36 : -12).h(14);
        this.toggleAll = new UIIcon(Icons.SQUARE, button -> this.toggleAllParticles());
        this.toggleAll.relative(this).x(1F, -26).y(1).wh(20, 20);
        this.toggleAll.setVisible(this.importing);
        this.rows = new Rows();
        this.rows.background();
        this.rows.scroll.cancelScrollEdge = inline;
        this.rows.relative(this).xy(6, 22).w(1F, -12).h(1F, -73);
        this.summary = UI.label(IKey.EMPTY);
        this.summary.relative(this).x(6).y(1F, -48).w(1F, -12).h(18);
        this.apply = new UIButton(key(this.importing ? "install" : "save"), button -> confirm.accept(this));
        this.apply.relative(this).x(1F, -6).anchorX(1F).y(1F, -26).w(inline ? 1F : 0.65F, inline ? -12 : -9).h(20);
        this.apply.tooltip(() -> this.apply.label.get());
        this.add(location, this.toggleAll, this.rows, this.summary, this.apply);
        if (!inline)
        {
            UIButton cancel = new UIButton(key("cancel"), button -> this.close());
            cancel.relative(this).x(6).y(1F, -26).w(0.35F, -9).h(20);
            this.add(cancel);
        }

        Map<String, List<ParticlePackArchive.Particle>> directories = new LinkedHashMap<>();
        for (var particle : pack.particles())
        {
            int slash = particle.key().lastIndexOf('/');
            String directory = slash < 0 ? "" : particle.key().substring(0, slash);
            directories.computeIfAbsent(directory, ignored -> new ArrayList<>()).add(particle);
        }
        List<Label<Row>> labels = new ArrayList<>();
        this.addDirectory(labels, directories, "", 0);
        this.rows.setList(labels);
        this.updateSummary();
    }

    UIOverlayPanel asOverlay()
    {
        this.overlay = new UIOverlayPanel(key(this.importing ? "import_preview" : "export_preview"));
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

    private void addDirectory(List<Label<Row>> labels, Map<String, List<ParticlePackArchive.Particle>> directories,
        String directory, int depth) throws IOException
    {
        for (var particle : directories.getOrDefault(directory, List.of()))
        {
            String name = particle.key().substring(particle.key().lastIndexOf('/') + 1);
            String path = ParticlePackArchive.particlePath(particle.key());
            IKey particleLabel = this.fileLabel(name, path);
            if (!this.available.contains(particle.key()) && this.files.get(path) != ParticlePackFiles.Status.CONFLICT)
            {
                particleLabel = key("texture_conflict").format(name);
            }
            labels.add(new Label<>(particleLabel, new Row(depth, Icons.PARTICLE, particle.key())));
            for (String texture : particle.textures())
            {
                labels.add(new Label<>(this.fileLabel(texture, texture), new Row(depth + 1, Icons.IMAGE, null)));
            }
            for (var dependency : particle.dependencies())
            {
                String id = dependency.plugin().isEmpty() ? dependency.id() : dependency.id() + " (" + dependency.plugin() + ")";
                IKey label = key("dependency_" + dependency.status()).format(id);
                labels.add(new Label<>(label, new Row(depth + 1,
                    dependency.kind().equals("model") ? Icons.BLOCK : Icons.IMAGE, null)));
            }
        }

        String prefix = directory.isEmpty() ? "" : directory + "/";
        Set<String> children = new TreeSet<>();
        for (String path : directories.keySet())
        {
            if (path.startsWith(prefix) && path.length() > prefix.length())
            {
                String child = path.substring(prefix.length());
                int slash = child.indexOf('/');
                children.add(slash < 0 ? child : child.substring(0, slash));
            }
        }
        for (String child : children)
        {
            labels.add(new Label<>(IKey.constant(child), new Row(depth, Icons.FOLDER, null)));
            this.addDirectory(labels, directories, prefix + child, depth + 1);
        }
    }

    private IKey fileLabel(String label, String path)
    {
        ParticlePackFiles.Status status = this.files.get(path);
        if (status == ParticlePackFiles.Status.CONFLICT) return key("conflict").format(label);
        if (status == ParticlePackFiles.Status.REUSED) return key("reused").format(label);
        return IKey.constant(label);
    }

    private void toggleAllParticles()
    {
        if (this.selected.size() == this.available.size())
        {
            this.selected.clear();
        }
        else
        {
            this.selected.addAll(this.available);
        }
        this.updateSummary();
    }

    private void updateSummary()
    {
        this.summary.label = this.busy ? key("working") : this.importing
            ? key("import_summary").format(this.selected.size(), this.pack.particles().size(), this.pack.particles().size() - this.available.size())
            : key("export_summary").format(this.pack.particles().size(), this.pack.files().size() - this.pack.particles().size());
        if (this.importing)
        {
            long textures = this.pack.particles().stream().filter(particle -> this.selected.contains(particle.key()))
                .flatMap(particle -> particle.textures().stream()).distinct().count();
            this.apply.label = key("install_counts").format(this.selected.size(), textures);
            boolean allSelected = !this.available.isEmpty() && this.selected.size() == this.available.size();
            this.toggleAll.both(allSelected ? Icons.CHECKMARK : Icons.SQUARE);
            this.toggleAll.tooltip(key(allSelected ? "clear" : "all"));
            this.toggleAll.setEnabled(!this.busy && !this.available.isEmpty());
        }
        this.apply.setEnabled(!this.busy && !this.selected.isEmpty());
    }

    Set<String> selected()
    {
        return Set.copyOf(this.selected);
    }

    void busy(boolean value)
    {
        this.busy = value;
        this.updateSummary();
    }

    private final class Rows extends UILabelList<Row>
    {
        Rows()
        {
            super(null);
            this.callback = labels ->
            {
                if (importing && !busy && !labels.isEmpty())
                {
                    String particle = labels.get(0).value.particle();
                    if (particle != null && available.contains(particle))
                    {
                        if (!selected.remove(particle)) selected.add(particle);
                        updateSummary();
                    }
                }
                this.deselect();
            };
        }

        @Override
        protected int indent(Label<Row> element)
        {
            return Math.min(element.value.depth() * 12, this.area.w / 2);
        }

        @Override
        protected void renderElementPart(UIContext context, Label<Row> element, int index, int x, int y,
            boolean hover, boolean current)
        {
            Row row = element.value;
            boolean lit = hover || current;
            int color = RowStyle.iconColor(lit);
            int left = x + this.rowContentX(element);
            float middle = y + this.rowHeight() / 2F;
            if (importing && row.particle() != null)
            {
                boolean checked = selected.contains(row.particle());
                Icon mark = available.contains(row.particle()) ? checked ? Icons.CHECKMARK : Icons.SQUARE : Icons.LOCKED;
                context.batcher.icon(mark, checked ? Colors.A100 | Colors.POSITIVE : color, left, middle, 0F, 0.5F);
                left += 18;
            }
            context.batcher.icon(row.icon(), color, left, middle, 0F, 0.5F);
            int textY = y + (this.rowHeight() - context.batcher.getFont().getHeight()) / 2;
            context.batcher.textShadow(this.elementToString(context, index, element), left + 18, textY, RowStyle.textColor(lit));
        }
    }
}
