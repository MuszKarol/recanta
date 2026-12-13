package io.github.muszkarol.recanta.sdk.model;

/**
 * @param receipt                  signed JWS to attach to the artifact, for example in a ticket footer
 * @param citationOutsideRetrieval true when the server flagged a citation for review
 * @param contentStored            true when the server keeps the question and answer for remediation; servers
 *                                 that predate content storage leave it out, which reads as false
 */
public record AnswerReceipt(String answerId, String receipt, boolean citationOutsideRetrieval,
        Boolean contentStored) {

    public AnswerReceipt {
        contentStored = Boolean.TRUE.equals(contentStored);
    }

    public AnswerReceipt(String answerId, String receipt, boolean citationOutsideRetrieval) {
        this(answerId, receipt, citationOutsideRetrieval, false);
    }
}
