# Deployment

| Path | Contents |
| --- | --- |
| `compose/` | Local stack, see its README |
| `helm/recanta-service/` | Chart for any service and the console |
| `services/` | Per-service values: namespace, image, wiring, secrets |
| `environments/<env>/` | Endpoints and sizes per environment (`common.yaml`, optional `<service>.yaml`) |
| `platform/` | Namespaces with default-deny policies |
| `argocd/` | AppProject, platform Application, one ApplicationSet per environment |

Decisions: [ADR 0016](../docs/adr/0016-deployment-layout.md).

## Render

```bash
helm template catalog-service helm/recanta-service \
  -f services/catalog-service.yaml -f environments/dev/common.yaml
```

## Cluster prerequisites

Argo CD, External Secrets with a `ClusterSecretStore` named `openbao`, Gateway API with a Gateway `recanta` in `recanta-edge`, KEDA, Prometheus Operator, Istio ambient, and the data and security operators. Their service names are listed in `environments/<env>/common.yaml`. Set `OPENFGA_STORE_ID` and `OPENFGA_MODEL_ID` there after creating the store.

## Install

```bash
kubectl apply -f argocd/project.yaml -f argocd/platform.yaml -f argocd/recanta-dev.yaml
```
