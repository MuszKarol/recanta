package io.github.muszkarol.recanta.indexing.index;

import java.util.Collection;
import java.util.List;

public interface ChunkIndex {

    void upsert(List<IndexedChunk> chunks);

    int countForVersion(String tenantId, String versionId);

    int setStatusForVersions(String tenantId, Collection<String> versionIds, PointStatus status);

    int setStatusForChunks(String tenantId, Collection<String> chunkIds, PointStatus status);
}
