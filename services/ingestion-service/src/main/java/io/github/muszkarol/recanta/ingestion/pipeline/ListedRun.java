package io.github.muszkarol.recanta.ingestion.pipeline;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** A run in a list, with the title and number of its version, so people need not recognise ids. */
public record ListedRun(@JsonUnwrapped PipelineRun run, String title, int number) {}
