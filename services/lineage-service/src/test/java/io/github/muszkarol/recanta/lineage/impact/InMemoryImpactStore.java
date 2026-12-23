package io.github.muszkarol.recanta.lineage.impact;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

final class InMemoryImpactStore implements ImpactStore {

    final Map<String, ImpactReport> reports = new HashMap<>();

    @Override
    public void save(ImpactReport report) {
        reports.put(report.impactId(), report);
    }

    @Override
    public Optional<ImpactReport> find(String tenantId, String impactId, boolean withExposures) {
        return Optional.ofNullable(reports.get(impactId)).filter(r -> r.tenantId().equals(tenantId))
                .map(r -> withExposures ? r : new ImpactReport(r.impactId(), r.tenantId(), r.scope(), r.targets(),
                        r.summary(), List.of(), r.computedAt(), r.computedBy(), r.hash()));
    }

    @Override
    public ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable PartyType type, int page, int size) {
        List<Exposure> all = reports.get(impactId).exposures().stream()
                .filter(e -> minLevel == null || e.level().compareTo(minLevel) >= 0)
                .filter(e -> type == null || e.type() == type).toList();
        return new ExposurePage(all.stream().skip((long) page * size).limit(size).toList(), page, size, all.size());
    }
}
