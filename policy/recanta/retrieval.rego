package recanta.retrieval

import rego.v1

# 0 Public, 1 Internal, 2 Confidential, 3 Restricted.
# Evaluated by access-decision-service; AccessPolicy in retrieval-service mirrors it for the MVP mode.
#
# Input: purpose, model {id, hosting}, grants [{id, active, purposes, allowed_models, max_level}].
# Output: decisions[grant_id] = {max_level, reason}; max_level -1 denies, with the reason code.

default model_cap := 1

model_cap := 3 if input.model.hosting == "local"

model_allowed(grant) if count(grant.allowed_models) == 0

model_allowed(grant) if input.model.id in grant.allowed_models

reason(grant) := "NO_GRANT" if {
	not grant.active
} else := "PURPOSE_NOT_ALLOWED" if {
	not input.purpose in grant.purposes
} else := "MODEL_NOT_ALLOWED" if {
	not model_allowed(grant)
} else := ""

decisions[grant.id] := {"max_level": min({grant.max_level, model_cap}), "reason": ""} if {
	some grant in input.grants
	reason(grant) == ""
}

decisions[grant.id] := {"max_level": -1, "reason": r} if {
	some grant in input.grants
	r := reason(grant)
	r != ""
}
