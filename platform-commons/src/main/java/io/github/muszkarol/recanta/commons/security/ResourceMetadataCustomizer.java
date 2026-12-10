package io.github.muszkarol.recanta.commons.security;

import java.util.function.Consumer;
import org.springframework.security.oauth2.server.resource.OAuth2ProtectedResourceMetadata;

/** Adjusts the RFC 9728 document served at /.well-known/oauth-protected-resource. */
@FunctionalInterface
public interface ResourceMetadataCustomizer extends Consumer<OAuth2ProtectedResourceMetadata.Builder> {
}
