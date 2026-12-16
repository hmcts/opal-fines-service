{{- define "opal.envSuffix" -}}
{{- (.Values.global | default dict).opalEnvSuffix | default "" -}}
{{- end -}}