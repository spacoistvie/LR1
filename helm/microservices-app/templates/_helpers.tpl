{{- define "tradingcore.selector" -}}
app: {{ .component | quote }}
app.kubernetes.io/instance: {{ .root.Release.Name | quote }}
{{- end -}}
