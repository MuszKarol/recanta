{{- define "recanta-service.name" -}}
{{- default .Release.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "recanta-service.labels" -}}
app.kubernetes.io/name: {{ include "recanta-service.name" . }}
app.kubernetes.io/part-of: recanta
app.kubernetes.io/version: {{ default .Chart.AppVersion .Values.image.tag | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end -}}

{{- define "recanta-service.selector" -}}
app.kubernetes.io/name: {{ include "recanta-service.name" . }}
app.kubernetes.io/part-of: recanta
{{- end -}}
