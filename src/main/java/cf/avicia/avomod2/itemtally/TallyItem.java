package cf.avicia.avomod2.itemtally;

/**
 * An item (stack) in a storage.
 *
 * @param data   how it looks and its tooltip, or null when only the name is known
 * @param inside the item it is inside of (emeralds in an emerald pouch), or null
 * @param note   something to say about this one, e.g. the state of a trade, or null
 */
record TallyItem(int slot, String name, long count, ItemData data, String inside, String note) {
    static TallyItem of(int slot, long count, ItemData data) {
        return new TallyItem(slot, data.name, count, data, null, null);
    }

    static TallyItem named(int slot, String name, long count) {
        return new TallyItem(slot, name, count, null, null, null);
    }

    TallyItem withData(ItemData newData) {
        return new TallyItem(slot, name, count, newData, inside, note);
    }

    TallyItem withSlot(int newSlot) {
        return new TallyItem(newSlot, name, count, data, inside, note);
    }

    TallyItem withNote(String newNote) {
        return new TallyItem(slot, name, count, data, inside, newNote);
    }
}
