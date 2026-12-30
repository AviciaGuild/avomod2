package cf.avicia.avomod2.itemtally;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What one storage (or one page of it) held when it was last seen.
 *
 * @param character the class it belongs to, or null for storages shared by the account
 * @param part      the page number, or the position of a build stand or pedestal; "" if there is only one
 */
record Section(StorageKind kind, String character, String part, long seenAt, List<TallyItem> items) {
    /** The storage this is a page of. */
    String storage() {
        return storageId(kind, character);
    }

    String id() {
        return part.isEmpty() ? storage() : storage() + "." + part;
    }

    static String storageId(StorageKind kind, String character) {
        return character == null ? kind.id : character + "." + kind.id;
    }

    int page() {
        return kind.hasPages ? Integer.parseInt(part) : 0;
    }

    TallyItem at(int slot) {
        for (TallyItem item : items) if (item.slot() == slot) return item;
        return null;
    }

    Map<String, Long> counts() {
        Map<String, Long> counts = new HashMap<>();
        for (TallyItem item : items) counts.merge(item.name(), item.count(), Long::sum);
        return counts;
    }
}
