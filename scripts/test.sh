#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

mvn -q compile dependency:copy-dependencies

java -cp 'target/classes:target/dependency/*' Tests
