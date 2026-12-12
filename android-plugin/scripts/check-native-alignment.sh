#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 2 ]]; then
    echo "usage: $0 <libRendererProxy.so> <llvm-readelf> [other .so ...]" >&2
    exit 2
fi

proxy="$1"
readelf="$2"
shift 2

max_load_alignment() {
    local maximum=0
    local value
    while read -r value; do
        (( value > maximum )) && maximum="$value"
    done < <("$readelf" -lW "$1" | awk '$1 == "LOAD" { print $NF }')
    printf "%d\n" "$maximum"
}

proxy_alignment="$(max_load_alignment "$proxy")"
if (( proxy_alignment < 16384 )); then
    echo "::error file=$proxy::libRendererProxy.so LOAD alignment is $proxy_alignment, expected >= 16384"
    exit 1
fi
echo "libRendererProxy.so is 16 KB aligned ($proxy_alignment bytes)."

failed=0
for library in "$@"; do
    alignment="$(max_load_alignment "$library")"
    if (( alignment >= 16384 )); then
        echo "$(basename "$library") is 16 KB aligned."
    elif [[ "${REQUIRE_ALL_16K:-0}" == "1" ]]; then
        echo "::error file=$library::$(basename "$library") LOAD alignment is $alignment, expected >= 16384"
        failed=1
    else
        echo "::warning file=$library::$(basename "$library") still uses $alignment-byte ELF alignment"
    fi
done
exit "$failed"
