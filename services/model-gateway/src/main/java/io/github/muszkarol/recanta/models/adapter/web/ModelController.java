package io.github.muszkarol.recanta.models.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.application.ModelService;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/models")
class ModelController {

    record ModelView(String id, ModelKind kind, ModelHosting hosting, Classification maxClassification,
            @Nullable Integer dimensions) {

        static ModelView of(ModelSpec m) {
            return new ModelView(m.id(), m.kind(), m.hosting(), m.maxClassification(), m.dimensions());
        }
    }

    private final ModelService models;

    ModelController(ModelService models) {
        this.models = models;
    }

    @GetMapping
    List<ModelView> list(@AuthenticationPrincipal Jwt jwt) {
        return models.models(CallerContext.from(jwt)).stream().map(ModelView::of).toList();
    }

    @PostMapping("/embeddings")
    ModelService.Embeddings embed(@AuthenticationPrincipal Jwt jwt,
            @RequestBody ModelService.EmbeddingRequest request) {
        return models.embed(CallerContext.from(jwt), request);
    }

    @PostMapping("/rerank")
    ModelService.Ranking rerank(@AuthenticationPrincipal Jwt jwt, @RequestBody ModelService.RerankRequest request) {
        return models.rerank(CallerContext.from(jwt), request);
    }

    @PostMapping("/chat")
    ModelService.ChatReply chat(@AuthenticationPrincipal Jwt jwt, @RequestBody ModelService.ChatRequest request) {
        return models.chat(CallerContext.from(jwt), request);
    }
}
