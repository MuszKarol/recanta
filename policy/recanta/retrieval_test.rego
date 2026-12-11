package recanta.retrieval_test

import data.recanta.retrieval
import rego.v1

grant(overrides) := object.union(
	{
		"id": "grt_1",
		"active": true,
		"purposes": ["customer-support"],
		"allowed_models": [],
		"max_level": 2,
	},
	overrides,
)

decide(g, hosting) := d if {
	d := retrieval.decisions[g.id] with input as {
		"purpose": "customer-support",
		"model": {"id": "bielik-11b", "hosting": hosting},
		"grants": [g],
	}
}

test_local_model_gets_the_grant_level if {
	decide(grant({}), "local") == {"max_level": 2, "reason": ""}
}

test_external_model_is_capped_at_internal if {
	decide(grant({}), "external") == {"max_level": 1, "reason": ""}
}

test_unknown_hosting_counts_as_external if {
	decide(grant({}), "unknown") == {"max_level": 1, "reason": ""}
}

test_inactive_grant_is_denied_first if {
	decide(grant({"active": false, "purposes": []}), "local") == {"max_level": -1, "reason": "NO_GRANT"}
}

test_purpose_must_be_granted if {
	decide(grant({"purposes": ["marketing"]}), "local") == {"max_level": -1, "reason": "PURPOSE_NOT_ALLOWED"}
}

test_model_must_be_allowed_when_listed if {
	decide(grant({"allowed_models": ["llama-3.3-70b"]}), "local") == {"max_level": -1, "reason": "MODEL_NOT_ALLOWED"}
	decide(grant({"allowed_models": ["bielik-11b"]}), "local") == {"max_level": 2, "reason": ""}
}

test_each_grant_is_decided if {
	result := retrieval.decisions with input as {
		"purpose": "customer-support",
		"model": {"id": "x", "hosting": "local"},
		"grants": [grant({}), grant({"id": "grt_2", "max_level": 3})],
	}
	result == {"grt_1": {"max_level": 2, "reason": ""}, "grt_2": {"max_level": 3, "reason": ""}}
}
