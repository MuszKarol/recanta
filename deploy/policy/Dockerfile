# OPA with the Recanta Rego bundle; build with policy/ as the context.
FROM openpolicyagent/opa:1.10.0-static
COPY recanta /policy/recanta
CMD ["run", "--server", "--addr", "127.0.0.1:8181", "--diagnostic-addr", ":8282", "--log-level", "error", \
     "--ignore", "*_test.rego", "/policy"]
