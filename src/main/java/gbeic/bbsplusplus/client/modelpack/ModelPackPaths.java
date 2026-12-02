package gbeic.bbsplusplus.client.modelpack;

import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

import static gbeic.bbsplusplus.client.modelpack.ModelPackException.Code.INVALID_PATH;

public final class ModelPackPaths
{
    private static final String INVALID_CHARACTERS = "<>:\"\\|?*";
    private static final Pattern DEVICE_NAME = Pattern.compile("con|prn|aux|nul|conin[$]|conout[$]|(?:com|lpt)[1-9¹²³]");

    private ModelPackPaths()
    {}

    public static String relative(String name) throws ModelPackException
    {
        if (name == null || name.isEmpty() || name.length() > 1024)
        {
            throw new ModelPackException(INVALID_PATH, String.valueOf(name));
        }

        String[] segments = name.split("/", -1);
        if (segments.length > 64)
        {
            throw new ModelPackException(INVALID_PATH, name);
        }

        for (String segment : segments)
        {
            int dot = segment.indexOf('.');
            String first = dot < 0 ? segment : segment.substring(0, dot);
            if (segment.isEmpty() || segment.length() > 255 || segment.endsWith(".") || segment.endsWith(" ")
                || segment.codePoints().anyMatch(c -> Character.isISOControl(c) || INVALID_CHARACTERS.indexOf(c) >= 0)
                || DEVICE_NAME.matcher(first.stripTrailing().toLowerCase(Locale.ROOT)).matches())
            {
                throw new ModelPackException(INVALID_PATH, name);
            }
        }

        return name;
    }

    static String parent(String path)
    {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    static boolean inside(String path, String directory)
    {
        return path.length() > directory.length() && path.startsWith(directory) && path.charAt(directory.length()) == '/';
    }

    public static String fold(String path)
    {
        return Normalizer.normalize(path, Normalizer.Form.NFC).toUpperCase(Locale.ROOT);
    }

    static Path resolve(Path root, String relative) throws ModelPackException
    {
        return root.resolve(relative(relative));
    }
}
