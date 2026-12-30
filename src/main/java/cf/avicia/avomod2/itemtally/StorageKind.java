package cf.avicia.avomod2.itemtally;

/** The places items can be. Ids are saved in files, so they must not change. */
enum StorageKind {
    INVENTORY("inventory", "Inventory", true, false),
    POUCH("pouch", "Pouch", true, false),
    CHARACTER_BANK("character_bank", "Character bank", true, true),
    TOMES("tomes", "Equipped tomes", true, false),
    ACCOUNT_BANK("account_bank", "Account bank", false, true),
    MISC_BUCKET("misc_bucket", "Misc bucket", false, true),
    BOOKSHELF("bookshelf", "Tome bookshelf", false, true),
    MARKET("market", "Trade market", false, false),
    BUILD_STAND("build_stand", "Build stand", false, false),
    PEDESTAL("pedestal", "Item pedestal", false, false);

    final String id;
    final String label;
    /** One per class instead of one per account. */
    final boolean perCharacter;
    final boolean hasPages;

    StorageKind(String id, String label, boolean perCharacter, boolean hasPages) {
        this.id = id;
        this.label = label;
        this.perCharacter = perCharacter;
        this.hasPages = hasPages;
    }

    static StorageKind byId(String id) {
        for (StorageKind kind : values()) if (kind.id.equals(id)) return kind;
        return null;
    }
}
