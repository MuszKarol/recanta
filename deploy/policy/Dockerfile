# OPA with the Recanta Rego bundle; build with policy/ as the context.
FROM openpolicyagent/opa:1.10.0-static@sha256:32f1544858be83d51ba15838ba0fca19235e260a4fb46b52fe3c977f6a131e40
COPY recanta /policy/recanta
CMD ["run", "--server", "--addr", "127.0.0.1:8181", "--diagnostic-addr", ":8282", "--log-level", "error", \
     "--ignore", "*_test.rego", "/policy"]
