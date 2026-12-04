#!/bin/sh
set -eu
cd "$(dirname "$0")"
./mvnw -q verify
exec java -jar target/adversax-1.0.0.jar config/sample.properties "$@"
