package recanta.retrieval

import rego.v1

# 0 Public, 1 Internal, 2 Confidential, 3 Restricted.
# Mirrored by AccessPolicy in retrieval-service; access-decision-service evaluates this file in phase 2.
default max_level := -1

max_level := min({input.grant.max_level, model_cap}) if {
	input.grant.active
	input.purpose in input.grant.purposes
	model_allowed
}

model_allowed if count(input.grant.allowed_models) == 0

model_allowed if input.model.id in input.grant.allowed_models

model_cap := 3 if input.model.hosting == "local"

model_cap := 1 if input.model.hosting == "external"
