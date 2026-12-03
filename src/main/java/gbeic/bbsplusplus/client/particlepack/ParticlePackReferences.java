package gbeic.bbsplusplus.client.particlepack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import gbeic.bbsplusplus.particles.ParticlePlusClient;
import mchorse.bbs_mod.particles.ParticleScheme;
import mchorse.bbs_mod.resources.Link;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

final class ParticlePackReferences
{
    private static final String LEGACY_TEXTURE = "textures/default_particles.png";

    record References(Set<Link> textures, Set<String> models) {}

    private ParticlePackReferences()
    {}

    static References read(String key, byte[] bytes) throws IOException
    {
        try
        {
            JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject effect = root.getAsJsonObject("particle_effect");
            JsonObject parameters = effect.getAsJsonObject("description").getAsJsonObject("basic_render_parameters");
            JsonObject components = effect.getAsJsonObject("components");
            Set<Link> textures = new LinkedHashSet<>();
            Set<String> models = new LinkedHashSet<>();
            String base = string(parameters.get("texture"));
            textures.add(base.isEmpty() ? ParticleScheme.DEFAULT_TEXTURE : texture(base));

            JsonElement morph = components.get(ParticlePlusClient.MORPH_COMPONENT);
            if (morph != null && morph.isJsonObject())
            {
                JsonElement form = morph.getAsJsonObject().get("form");
                if (form != null)
                {
                    collectForm(form, textures, models);
                }
            }
            return new References(Collections.unmodifiableSet(textures), Collections.unmodifiableSet(models));
        }
        catch (JsonParseException | UnsupportedOperationException | IllegalStateException | ClassCastException | NullPointerException error)
        {
            throw new IOException("Invalid particle JSON: " + key, error);
        }
    }

    private static void collectForm(JsonElement form, Set<Link> textures, Set<String> models)
    {
        var pending = new ArrayDeque<JsonElement>();
        pending.push(form);
        while (!pending.isEmpty())
        {
            JsonElement next = pending.pop();
            if (next.isJsonArray())
            {
                next.getAsJsonArray().forEach(pending::push);
            }
            else if (next.isJsonObject())
            {
                JsonObject fields = next.getAsJsonObject();
                String model = string(fields.get("model"));
                String texture = string(fields.get("texture"));
                if (!model.isEmpty()) models.add(model);
                if (!texture.isEmpty()) textures.add(Link.create(texture));
                fields.entrySet().forEach(field -> pending.push(field.getValue()));
            }
        }
    }

    static void validate(ParticlePackArchive.Pack pack) throws IOException
    {
        for (ParticlePackArchive.Particle particle : pack.particles())
        {
            String path = ParticlePackArchive.particlePath(particle.key());
            References references = read(particle.key(), pack.files().get(path));
            Set<String> bundled = new LinkedHashSet<>();
            for (Link texture : references.textures())
            {
                if (Link.isAssets(texture) && texture.path.startsWith("textures/") && pack.files().containsKey(texture.path))
                {
                    bundled.add(texture.path);
                }
            }
            if (!bundled.equals(new LinkedHashSet<>(particle.textures())))
            {
                throw new IOException("Bundled textures do not match references in " + particle.key());
            }
        }
    }

    private static Link texture(String value)
    {
        if (value.equals("textures/particle/particles"))
        {
            return Link.assets(LEGACY_TEXTURE);
        }
        Link link = Link.create(value);
        return link.source.equals("b.a") || link.source.equals("c.s") ? Link.assets(link.path) : link;
    }

    private static String string(JsonElement value)
    {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }
}
