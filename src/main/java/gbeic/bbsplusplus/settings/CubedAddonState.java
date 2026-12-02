package gbeic.bbsplusplus.settings;

/** Runtime state of the BBS Addons switch. Legacy BBS builds stay enabled. */
public final class CubedAddonState
{
    private static volatile boolean enabled = true;
    private static volatile long revision;

    private CubedAddonState()
    {}

    public static boolean isEnabled()
    {
        return enabled;
    }

    public static long revision()
    {
        return revision;
    }

    public static void setEnabled(boolean value)
    {
        if (enabled != value)
        {
            revision++;
            enabled = value;
        }
    }
}
