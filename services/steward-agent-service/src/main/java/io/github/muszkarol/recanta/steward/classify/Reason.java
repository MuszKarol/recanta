package io.github.muszkarol.recanta.steward.classify;

/** Why a change was judged material or not. */
public enum Reason {
    /** Numbers, amounts, percentages or thresholds differ. */
    NUMBERS,
    /** Dates or month names differ. */
    DATES,
    /** Words of obligation, permission, prohibition or negation differ. */
    OBLIGATION,
    /** The local model judged the wording change material. */
    MODEL,
    /** The local model could not be asked; a person decides. */
    UNASSESSED,
    /** Only case, spacing or punctuation changed, or the model judged the change cosmetic. */
    COSMETIC
}
