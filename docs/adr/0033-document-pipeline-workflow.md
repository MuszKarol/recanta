# 0033. A Temporal workflow follows each document version through the pipeline

- Status: accepted
- Date: 2026-12-12

## Context

The architecture runs the knowledge pipeline (uploaded, extracted, cleaned, PII processed, review, approved, indexed, published) as a Temporal workflow per document, with each step also an event in Kafka. Today the services are choreographed over Kafka: each consumes the previous step's event, stores its outcome per version and publishes the next. Consumers are idempotent and Kafka keeps the inputs, so a service that is down catches up when it returns. What is missing is a per-version view: where a document is, how long each step took, which documents are stuck, and how long one has waited for a person.

## Decision

- ingestion-service, which starts the pipeline, hosts a `PipelineWorkflow` per version (workflow id `pipeline-<versionId>`, task queue `document-pipeline`). It tracks the choreography instead of calling the services: moving steps into activities would couple five services to one orchestrator and duplicate the retries Kafka already gives.
- A listener in its own consumer group turns every stage event into a signal with `signalWithStart`, so the first event of any stage starts the workflow and ordering between topics does not matter. A version's furthest stage wins; older or repeated stages only fill the timeline. PUBLISHED, REJECTED and FAILED end the workflow. A rejection is read from `review.state_changed`, which names only the review task, so the task is linked to its version from `review.requested`.
- Timeouts are fixed when a workflow starts: 30 minutes for an automated step, 72 hours for a review decision, 30 days without progress before the workflow gives up. A step past its timeout marks the run STALLED once, audits `pipeline.stalled` and counts `recanta.pipeline.stalled`; progress clears the stall. After the last limit the run is ABANDONED and audited.
- Activities write a read model (`pipeline_run`, `pipeline_step`). `GET /api/uploads/{versionId}/pipeline` and `GET /api/pipeline/runs?state=STALLED` read it, so the console shows timelines without querying Temporal.
- Temporal can be switched off (`PIPELINE_TEMPORAL_ENABLED=false`); the pipeline then runs as before, without the timeline.

## Consequences

- The services and their events do not change. The workflow sees what the events say, so a step that fails without publishing shows up as a stall, not as a failure with a reason.
- On first start the consumer group reads the retained history of the topics and rebuilds runs for versions already in flight. Versions waiting in review then count their timeout from that moment.
- A malformed old record blocks its partition for the retry window (30 seconds) before it goes to the dead letter topic, which delays later events of that topic for the tracker as it does for every other consumer.
- Re-driving a stalled step (republishing its input) is left to an operator; the consumers' per-version idempotency makes that safe.
- `PipelineWorkflowImpl` needs Temporal versioning once it changes with runs in flight, as the recall workflow does (ADR 0014).
