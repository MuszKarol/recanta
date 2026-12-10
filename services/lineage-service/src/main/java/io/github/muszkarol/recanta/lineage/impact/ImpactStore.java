package io.github.muszkarol.recanta.lineage.impact;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface ImpactStore {

    record ExposurePage(List<Exposure> items, int page, int size, long total) {}

    void save(ImpactReport report);

    /** The report; exposures are loaded only when asked for, as they can run into thousands of rows. */
    Optional<ImpactReport> find(String tenantId, String impactId, boolean withExposures);

    ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable PartyType type, int page, int size);
}
