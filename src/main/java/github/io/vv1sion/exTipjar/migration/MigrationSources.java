package github.io.vv1sion.exTipjar.migration;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MigrationSources {

    private static final Map<String, MigrationSource> SOURCES = Map.of(
        "tipme", new TipmeMigrationSource()
    );

    private MigrationSources() {
    }

    public static MigrationSource get(String key) {
        return SOURCES.get(key.toLowerCase(Locale.ROOT));
    }

    public static List<String> keys() {
        return List.copyOf(SOURCES.keySet());
    }
}
