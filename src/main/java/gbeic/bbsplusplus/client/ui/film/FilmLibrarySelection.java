package gbeic.bbsplusplus.client.ui.film;

import mchorse.bbs_mod.utils.DataPath;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class FilmLibrarySelection
{
    private final Set<String> paths = new LinkedHashSet<>();
    private Object world;
    private String anchor;

    public boolean bind(Object world)
    {
        if (this.world != world)
        {
            this.clear();
            this.world = world;
            return true;
        }
        return false;
    }

    public void clear()
    {
        this.paths.clear();
        this.anchor = null;
    }

    public void retain(Collection<DataPath> available)
    {
        Set<String> existing = new LinkedHashSet<>();
        for (DataPath path : available)
        {
            if (!path.folder)
            {
                existing.add(path.toString());
            }
        }
        this.paths.retainAll(existing);
        if (!existing.contains(this.anchor))
        {
            this.anchor = null;
        }
    }

    public boolean isEmpty()
    {
        return this.paths.isEmpty();
    }

    public boolean contains(DataPath path)
    {
        return !path.folder && this.paths.contains(path.toString());
    }

    public boolean hasGroup(DataPath path)
    {
        return path != null && this.paths.size() >= 2 && this.contains(path);
    }

    public List<String> group(DataPath path)
    {
        return this.hasGroup(path) ? List.copyOf(this.paths) : List.of();
    }

    public List<DataPath> visibleRows(List<DataPath> visible, DataPath first)
    {
        List<DataPath> selected = new ArrayList<>();
        if (first != null && this.contains(first))
        {
            selected.add(first);
        }
        for (DataPath path : visible)
        {
            if (!path.equals(first) && this.contains(path))
            {
                selected.add(path);
            }
        }
        return selected;
    }

    public void click(DataPath path, List<DataPath> visible, boolean ctrl, boolean shift)
    {
        String clicked = path.toString();
        if (shift && this.anchor != null)
        {
            int start = -1;
            int end = visible.indexOf(path);
            for (int i = 0; i < visible.size(); i++)
            {
                DataPath row = visible.get(i);
                if (!row.folder && this.anchor.equals(row.toString()))
                {
                    start = i;
                    break;
                }
            }
            if (start >= 0 && end >= 0)
            {
                if (!ctrl)
                {
                    this.paths.clear();
                }
                for (int i = Math.min(start, end); i <= Math.max(start, end); i++)
                {
                    DataPath row = visible.get(i);
                    if (!row.folder)
                    {
                        this.paths.add(row.toString());
                    }
                }
                return;
            }
        }
        if (!ctrl)
        {
            this.paths.clear();
        }
        if (!this.paths.add(clicked) && ctrl)
        {
            this.paths.remove(clicked);
        }
        this.anchor = clicked;
    }
}
