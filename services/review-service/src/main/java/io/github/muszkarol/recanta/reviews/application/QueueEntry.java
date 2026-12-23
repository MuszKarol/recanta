package io.github.muszkarol.recanta.reviews.application;

import io.github.muszkarol.recanta.reviews.domain.ReviewItem;
import java.util.List;

/**
 * An item as one caller sees it.
 *
 * @param roles     the item's reviewer roles the caller holds
 * @param canDecide whether a decision from the caller would pass the queue's checks now
 * @param overdue   open past its due time
 */
public record QueueEntry(ReviewItem item, List<String> roles, boolean canDecide, boolean overdue) {}
