package io.github.muszkarol.recanta.indexing.index;

/** Retrieval filters on {@code status = PUBLISHED}, so a status change hides points without re-indexing. */
public enum PointStatus { INDEXED, PUBLISHED, ARCHIVED, RECALLED }
