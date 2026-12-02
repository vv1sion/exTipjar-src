package github.io.vv1sion.exTipjar.migration;

import github.io.vv1sion.exTipjar.ExTipjar;
import java.util.List;

public interface MigrationSource {

    String key();

    List<LegacyJar> read(ExTipjar plugin) throws MigrationException;
}
