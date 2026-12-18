package io.github.muszkarol.recanta.commons.storage;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryObjectStorage implements ObjectStorage {

    private final Map<URI, byte[]> objects = new ConcurrentHashMap<>();

    @Override
    public URI put(String bucket, String key, byte[] content, String contentType) {
        URI uri = ObjectStorage.uri(bucket, key);
        objects.put(uri, content.clone());
        return uri;
    }

    @Override
    public byte[] get(URI uri) {
        byte[] content = objects.get(uri);
        if (content == null) {
            throw new IllegalArgumentException("No object " + uri);
        }
        return content.clone();
    }

    @Override
    public void delete(URI uri) {
        objects.remove(uri);
    }

    public boolean contains(URI uri) {
        return objects.containsKey(uri);
    }

    public int size() {
        return objects.size();
    }
}
