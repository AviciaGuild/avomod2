package cf.avicia.avomod2.itemtally;

import java.util.regex.Pattern;

/** The menus that show stored items or classes. Wynncraft draws most titles as an image: a glyph in a custom font. */
enum MenuKind {
    ACCOUNT_BANK(StorageKind.ACCOUNT_BANK), CHARACTER_BANK(StorageKind.CHARACTER_BANK), MISC_BUCKET(StorageKind.MISC_BUCKET),
    BOOKSHELF(StorageKind.BOOKSHELF), POUCH(StorageKind.POUCH), TOMES(StorageKind.TOMES), TRADES(StorageKind.MARKET),
    TRADE_DETAILS(StorageKind.MARKET), SELL(null), BUY(null), BUILD_STAND(StorageKind.BUILD_STAND), PEDESTAL(StorageKind.PEDESTAL),
    CLASS_MENU(null), BACKUPS(null), PENDING_DELETIONS(null);

    private static final String BANK = "\uDAFF\uDFF0\uE00F\uDAFF\uDF68", MARKET = "\uDAFF\uDFE8";
    private static final Pattern POUCH_TITLE = Pattern.compile("\\w+'s? Pouch");

    final StorageKind storage;

    MenuKind(StorageKind storage) {
        this.storage = storage;
    }

    /** Null for every other menu. */
    static MenuKind of(String title) {
        if (title.startsWith(BANK)) {
            return switch (title.substring(BANK.length())) {
                case "\uF000" -> ACCOUNT_BANK;
                case "\uF001" -> CHARACTER_BANK;
                case "\uF004" -> MISC_BUCKET;
                case "\uF005" -> BOOKSHELF;
                default -> null; // F002 and F003 are the block banks: building blocks aren't items
            };
        }
        if (title.startsWith(MARKET + "\uE014")) return SELL; // followed by the amount
        if (title.startsWith(MARKET + "\uE015")) return BUY;
        return switch (title) {
            case MARKET + "\uE013" -> TRADES;
            case MARKET + "\uE012" -> TRADE_DETAILS;
            case "\uDAFF\uDFDB\uE005" -> TOMES;
            case "\uDAFF\uDFD5\uE01F" -> CLASS_MENU;
            case "\uDAFF\uDFF5\uE022" -> BACKUPS;
            case "\uDAFF\uDFD4\uE021" -> PENDING_DELETIONS;
            case "Build Stand" -> BUILD_STAND;
            case "Item Pedestal" -> PEDESTAL;
            default -> POUCH_TITLE.matcher(title).matches() ? POUCH : null;
        };
    }
}
