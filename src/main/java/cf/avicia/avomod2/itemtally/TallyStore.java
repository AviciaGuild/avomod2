package cf.avicia.avomod2.itemtally;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Saves the tally in a folder: index.json, and a compressed file per storage page. A page of similar items compresses to
 * about 0.4 KB per item and tooltip page, and only the pages that changed are written.
 */
final class TallyStore {
    private static final String SECTION_SUFFIX = ".json.gz";

    private final Path folder;

    TallyStore(Path folder) {
        this.folder = folder;
    }

    Tally load() {
        Tally tally = new Tally();
        if (!Files.isDirectory(folder)) return tally;
        Path index = folder.resolve("index.json");
        if (Files.exists(index)) {
            try {
                tally.indexFromJson(JsonParser.parseString(Files.readString(index)).getAsJsonObject());
            } catch (Exception e) {
                setAside(index, e);
            }
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(folder)) {
            stream.filter(p -> p.getFileName().toString().endsWith(SECTION_SUFFIX)).forEach(files::add);
        } catch (IOException e) {
            e.printStackTrace();
        }
        for (Path file : files) {
            try (Reader reader = new InputStreamReader(new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8)) {
                Section section = sectionFromJson(JsonParser.parseReader(reader).getAsJsonObject());
                if (section != null) tally.sections.put(section.id(), section);
            } catch (Exception e) {
                setAside(file, e);
            }
        }
        return tally;
    }

    /** Writes what changed since the last save. Anything that can't be written is tried again next time. */
    void save(Tally tally) {
        try {
            if (tally.dirtySections.isEmpty() && !tally.dirtyIndex) return;
            Files.createDirectories(folder);
            for (Iterator<String> it = tally.dirtySections.iterator(); it.hasNext(); ) {
                String id = it.next();
                Path file = folder.resolve(id + SECTION_SUFFIX);
                Section section = tally.sections.get(id);
                if (section == null) Files.deleteIfExists(file);
                else write(file, sectionToJson(section).toString(), true);
                it.remove();
            }
            if (tally.dirtyIndex) {
                write(folder.resolve("index.json"), tally.indexToJson().toString(), false);
                tally.dirtyIndex = false;
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** Through a temporary file, so a crash halfway never leaves a broken one. */
    private void write(Path file, String text, boolean compressed) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer writer = new OutputStreamWriter(compressed ? new GZIPOutputStream(Files.newOutputStream(temporary)) : Files.newOutputStream(temporary), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Keeps an unreadable file under another name, instead of overwriting it. */
    private static void setAside(Path file, Exception cause) {
        System.out.println("[AvoMod] Couldn't read " + file + ": " + cause);
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static JsonObject sectionToJson(Section section) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", section.kind().id);
        if (section.character() != null) json.addProperty("class", section.character());
        json.addProperty("part", section.part());
        json.addProperty("seenAt", section.seenAt());
        JsonArray items = new JsonArray();
        for (TallyItem item : section.items()) {
            JsonObject o = new JsonObject();
            o.addProperty("slot", item.slot());
            o.addProperty("name", item.name());
            o.addProperty("count", item.count());
            if (item.inside() != null) o.addProperty("inside", item.inside());
            if (item.note() != null) o.addProperty("note", item.note());
            if (item.data() != null) o.add("data", item.data().toJson());
            items.add(o);
        }
        json.add("items", items);
        return json;
    }

    /** Null for a storage this version doesn't know. */
    static Section sectionFromJson(JsonObject json) {
        StorageKind kind = StorageKind.byId(json.get("kind").getAsString());
        if (kind == null) return null;
        List<TallyItem> items = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("items")) {
            JsonObject o = e.getAsJsonObject();
            ItemData data = o.has("data") ? ItemData.fromJson(o.getAsJsonObject("data")) : null;
            String name = o.get("name").getAsString();
            if (data != null && WynnText.withoutVariant(data.name).replace("֎", "").equals(name)) name = data.name; // saved before variants were told apart
            items.add(new TallyItem(o.get("slot").getAsInt(), name, o.get("count").getAsLong(), data, text(o, "inside"), text(o, "note")));
        }
        return new Section(kind, text(json, "class"), json.get("part").getAsString(), json.get("seenAt").getAsLong(), List.copyOf(items));
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : null;
    }
}
