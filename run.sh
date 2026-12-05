#!/bin/sh
set -eu
cd "$(dirname "$0")"
./mvnw -q verify
if [ "$#" -eq 0 ]; then
    exec java -jar target/adversax-1.0.0.jar tournament config/tournament.properties
fi
if [ "$1" = "tournament" ]; then
    exec java -jar target/adversax-1.0.0.jar "$@"
fi
exec java -jar target/adversax-1.0.0.jar config/sample.properties "$@"
