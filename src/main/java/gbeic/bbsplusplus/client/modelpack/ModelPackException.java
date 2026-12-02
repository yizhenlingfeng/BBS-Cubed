package gbeic.bbsplusplus.client.modelpack;

import java.io.IOException;

public final class ModelPackException extends IOException
{
    public enum Code
    {
        INVALID_MANIFEST, UNSUPPORTED_FORMAT, UNSUPPORTED_VERSION, UNSUPPORTED_ENTRY_TYPE,
        INVALID_PATH, INVALID_ARCHIVE, LIMIT_EXCEEDED, MODEL_NOT_FOUND, INVALID_FORM,
        TARGET_CONFLICT, ARCHIVE_CHANGED, INSTALL_FAILED
    }

    private final Code code;

    public ModelPackException(Code code, String detail)
    {
        this(code, detail, null);
    }

    public ModelPackException(Code code, String detail, Throwable cause)
    {
        super(detail, cause);
        this.code = code;
    }

    public Code code()
    {
        return this.code;
    }
}
