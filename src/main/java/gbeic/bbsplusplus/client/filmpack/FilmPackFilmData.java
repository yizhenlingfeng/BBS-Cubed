package gbeic.bbsplusplus.client.filmpack;

import mchorse.bbs_mod.data.KeyType;
import mchorse.bbs_mod.data.storage.DataStorage;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

final class FilmPackFilmData
{
    private static final int HEADER = 0x42425331; // BBS1
    private static final int MAX_DEPTH = 128;
    private static final int MAX_VALUES = 2_000_000;
    private static final long MAX_DATA_BYTES = 256L << 20;
    private final DataInputStream input;
    private final KeyType keyType;
    private final BitSet keys = new BitSet();
    private long bytesLeft = MAX_DATA_BYTES;
    private int valuesLeft = MAX_VALUES;

    private FilmPackFilmData(DataInputStream input) throws IOException
    {
        this.input = input;
        require(input.readInt() == HEADER);
        int width = input.readUnsignedByte();
        require(width <= KeyType.INT.type);
        this.keyType = KeyType.from((byte) width);
        int count = this.readIndex();
        require(count >= 0 && count <= MAX_VALUES);
        for (int index = 0; index < count; index++)
        {
            int key = this.readIndex();
            require(key >= 0 && key < count && !this.keys.get(key));
            this.keys.set(key);
            this.readString();
        }
    }

    static void verify(Path path) throws IOException
    {
        try (var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path)))))
        {
            FilmPackFilmData data = new FilmPackFilmData(input);
            int type = input.readUnsignedByte();
            require(type == BaseType.TYPE_MAP);
            data.readValue(type, 0);
            require(input.read() == -1);
        }
        catch (IOException exception)
        {
            var error = new FilmPackScan.Problem("import_film_invalid", path.getFileName().toString());
            error.initCause(exception);
            throw error;
        }
    }

    static void restore(Path path, String sourceScope, Set<String> films, Map<String, String> links) throws IOException
    {
        verify(path);
        if (sourceScope.isEmpty() && links.isEmpty()) return;

        MapType data;
        try (var input = new GZIPInputStream(Files.newInputStream(path)))
        {
            data = DataStorage.readFromStream(input).asMap();
        }
        if (FilmPackReferences.rebindWorld(data, "", sourceScope, films, links))
        {
            try (var output = Files.newOutputStream(path))
            {
                FilmPackScan.writeFilm(output, data);
            }
        }
    }

    /* Validate lengths before the native film reader allocates arrays or recurses into maps. */
    private void readValue(int type, int depth) throws IOException
    {
        require(depth <= MAX_DEPTH && this.valuesLeft-- > 0);
        switch (type)
        {
            case BaseType.TYPE_MAP, BaseType.TYPE_LIST ->
            {
                int count = this.input.readInt();
                require(count >= 0 && count <= this.valuesLeft);
                for (int index = 0; index < count; index++)
                {
                    if (type == BaseType.TYPE_MAP)
                    {
                        int key = this.readIndex();
                        require(key >= 0 && this.keys.get(key));
                    }
                    this.readValue(this.input.readUnsignedByte(), depth + 1);
                }
            }
            case BaseType.TYPE_STRING -> this.readString();
            case BaseType.TYPE_BYTE -> this.skip(1);
            case BaseType.TYPE_SHORT -> this.skip(2);
            case BaseType.TYPE_INT, BaseType.TYPE_FLOAT -> this.skip(4);
            case BaseType.TYPE_LONG, BaseType.TYPE_DOUBLE -> this.skip(8);
            case BaseType.TYPE_BYTE_ARRAY -> this.readArray(1);
            case BaseType.TYPE_SHORT_ARRAY -> this.readArray(2);
            case BaseType.TYPE_INT_ARRAY -> this.readArray(4);
            case BaseType.TYPE_LONG_ARRAY -> this.readArray(8);
            default -> throw new IOException("Unknown BBS data type");
        }
    }

    private int readIndex() throws IOException
    {
        return this.keyType.read(this.input);
    }

    private void readArray(int width) throws IOException
    {
        this.skip((long) this.input.readInt() * width);
    }

    private void readString() throws IOException
    {
        String value = this.input.readUTF();
        // Modified UTF-8 uses at least one byte per UTF-16 code unit.
        this.consume(value.length());
    }

    private void skip(long length) throws IOException
    {
        this.consume(length);
        this.input.skipNBytes(length);
    }

    private void consume(long length) throws IOException
    {
        require(length >= 0 && length <= this.bytesLeft);
        this.bytesLeft -= length;
    }

    private static void require(boolean valid) throws IOException
    {
        if (!valid) throw new IOException("Invalid BBS film data");
    }
}
