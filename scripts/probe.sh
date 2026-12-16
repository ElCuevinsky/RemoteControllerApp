#!/usr/bin/env bash
# Fase 0: valida qué soporta la TV. Uso: TV_IP=... TV_PSK=... bash scripts/probe.sh
set -u
: "${TV_IP:?Define TV_IP}"
: "${TV_PSK:?Define TV_PSK}"
OUT="${OUT:-docs/probe-output}"
mkdir -p "$OUT"
FMT='HTTP %{http_code} | %{time_total}s\n'

rpc() { # servicio nombre método params
  local svc=$1 name=$2 method=$3 params=${4:-[]}
  echo "== $name ($svc/$method)"
  curl -s -m 5 -o "$OUT/$name.json" -w "$FMT" -X POST "http://$TV_IP/sony/$svc" \
    -H "Content-Type: application/json" -H "X-Auth-PSK: $TV_PSK" \
    -d "{\"method\":\"$method\",\"params\":$params,\"id\":1,\"version\":\"1.0\"}" | tee -a "$OUT/timings.txt"
  head -c 400 "$OUT/$name.json"; echo
}

ircc() { # nombre código
  echo "== IRCC $1"
  curl -s -m 5 -o "$OUT/ircc_$1.xml" -w "$FMT" -X POST "http://$TV_IP/sony/IRCC" \
    -H 'Content-Type: text/xml; charset=UTF-8' \
    -H 'SOAPACTION: "urn:schemas-sony-com:service:IRCC:1#X_SendIRCC"' \
    -H "X-Auth-PSK: $TV_PSK" \
    -d "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:X_SendIRCC xmlns:u=\"urn:schemas-sony-com:service:IRCC:1\"><IRCCCode>$2</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>" | tee -a "$OUT/timings.txt"
}

: > "$OUT/timings.txt"
rpc system   system_info       getSystemInformation
rpc system   power_status      getPowerStatus
rpc system   ircc_codes        getRemoteControllerInfo
rpc audio    volume_info       getVolumeInformation
rpc avContent input_status     getCurrentExternalInputsStatus '[]'
rpc system   methods_system    getMethodTypes '[""]'
rpc audio    methods_audio     getMethodTypes '[""]'
rpc avContent methods_avcontent getMethodTypes '[""]'
rpc appControl app_list        getApplicationList

read -r -p "Probar botón Home por IRCC (envía un comando real a la TV)? [s/N] " a
if [[ "${a:-n}" =~ ^[sS]$ ]]; then ircc home AAAAAQAAAAEAAABgAw==; fi

read -r -p "Cambiar a HDMI 2 por REST? [s/N] " a
if [[ "${a:-n}" =~ ^[sS]$ ]]; then
  rpc avContent set_hdmi2 setPlayContent '[{"uri":"extInput:hdmi?port=2"}]'
fi

echo; echo "Listo. Revisa $OUT/ (timings.txt tiene los tiempos)."
