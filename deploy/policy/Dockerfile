# OPA with the Recanta Rego bundle; build with policy/ as the context.
FROM openpolicyagent/opa:1.23.3-static@sha256:897ef5d4b6620fdefbf24cc2bcb82d1fddc66d0f89235f4ca723710b722323a2
COPY recanta /policy/recanta
CMD ["run", "--server", "--addr", "127.0.0.1:8181", "--diagnostic-addr", ":8282", "--log-level", "error", \
     "--ignore", "*_test.rego", "/policy"]
